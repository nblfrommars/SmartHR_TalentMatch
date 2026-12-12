import { setTimeout as sleep } from 'node:timers/promises';
import { config } from '../config.js';
import { logger } from '../logger.js';
import { kafkaMessages } from '../metrics.js';
import {
  createKafka,
  createProducer,
  DLQ_ERROR_HEADER,
  DLQ_OFFSET_HEADER,
  DLQ_SUFFIX,
  fetchConsumerLag,
} from './client.js';
import { parseEnvelope, PoisonMessageError } from './envelope.js';
import { APPLICATION_EVENTS_TOPIC, handleApplicationEvent } from './handlers/application-events.js';
import { handleJobEvent, JOB_EVENTS_TOPIC } from './handlers/job-events.js';

export const HANDLERS = {
  [JOB_EVENTS_TOPIC]: handleJobEvent,
  [APPLICATION_EVENTS_TOPIC]: handleApplicationEvent,
};

/**
 * Xử lý một message: thử lại theo retryBackoffMs, hết lượt (hoặc gặp poison message) thì đẩy
 * vào <topic>.DLQ rồi đi tiếp, để một message lỗi không chặn cả partition.
 * Tách riêng khỏi kafkajs để test được.
 */
export async function processMessage(args) {
  const result = await processMessageInner(args);
  kafkaMessages.inc({ topic: args.topic, result });
  return result;
}

async function processMessageInner({ pool, topic, message, heartbeat, sendToDlq, backoffMs }) {
  const handler = HANDLERS[topic];
  let log = logger.child({ topic, offset: message.offset });

  let envelope;
  try {
    envelope = parseEnvelope(message.value);
  } catch (err) {
    log.error({ err }, 'Message không hợp lệ, đẩy vào DLQ');
    await sendToDlq(topic, message, err);
    return 'dlq';
  }
  log = log.child({ correlationId: envelope.correlationId ?? undefined });

  for (let attempt = 0; ; attempt++) {
    try {
      const handled = await handler(pool, envelope);
      log.debug({ eventId: envelope.eventId, type: envelope.type, handled }, 'Đã xử lý event');
      return handled ? 'handled' : 'ignored';
    } catch (err) {
      if (err instanceof PoisonMessageError || attempt >= backoffMs.length) {
        log.error({ err, eventId: envelope.eventId, type: envelope.type, attempt }, 'Xử lý event thất bại, đẩy vào DLQ');
        await sendToDlq(topic, message, err);
        return 'dlq';
      }
      log.warn({ err: err.message, eventId: envelope.eventId, attempt }, 'Xử lý event lỗi, sẽ thử lại');
      await sleep(backoffMs[attempt]);
      await heartbeat();
    }
  }
}

/**
 * Tạo topic nếu chưa có. Kafka mới tinh chưa có topic nào cho tới khi producer gửi message đầu tiên;
 * subscribe khi topic chưa tồn tại làm kafkajs báo "This server does not host this topic-partition"
 * và consumer crash (process thoát một lần rồi Docker mới dựng lại).
 * Topic đã có thì giữ nguyên; producer (job-service, user-cv) tạo trước với cấu hình của họ cũng không sao.
 */
export async function ensureTopics(admin, topics, { numPartitions = 3, replicationFactor = 1 } = {}) {
  const existing = new Set(await admin.listTopics());
  const missing = topics.filter((t) => !existing.has(t));
  if (missing.length === 0) return [];
  await admin.createTopics({
    waitForLeaders: true,
    topics: missing.map((topic) => ({ topic, numPartitions, replicationFactor })),
  });
  logger.info({ topics: missing }, 'Đã tạo topic Kafka còn thiếu');
  return missing;
}

/**
 * Thử lại khi Kafka trả lỗi tạm thời (`retriable`), ví dụ `UNKNOWN_TOPIC_OR_PARTITION` lúc service khác đang tạo
 * cùng topic, hoặc broker chưa bầu xong leader khi Kafka vừa khởi động. Lỗi khác thì ném ra ngay.
 */
export async function retryKafka(label, fn, { attempts = 10, delayMs = 1000, sleep = defaultSleep } = {}) {
  for (let attempt = 1; ; attempt += 1) {
    try {
      return await fn();
    } catch (err) {
      if (!err?.retriable || attempt >= attempts) throw err;
      logger.warn({ err: err.message, attempt, label }, 'Kafka chưa sẵn sàng, thử lại');
      await sleep(delayMs * Math.min(attempt, 5));
    }
  }
}

function defaultSleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

/**
 * Mỗi topic một consumer (một consumer group riêng). Trước đây một consumer đọc cả 2 topic, xử lý tuần tự:
 * khi job_application.created đến trước job.created, handler ngủ chờ thử lại (tổng ~36 giây) và chặn luôn việc
 * đọc job.events, tức chặn chính snapshot nó đang chờ, nên message chắc chắn rơi vào DLQ.
 * job.events giữ group cũ (offset đã commit); job.application.events dùng group mới `<group>-applications`.
 * Lần đầu chạy, group mới lấy offset group cũ đã commit cho topic đó (seedOffsetsFromGroup) để đọc tiếp đúng chỗ,
 * không đọc lại cả lịch sử (event cũ của tin đã xóa sẽ chờ thử lại rồi rơi vào DLQ, chặn thông báo mới).
 */
export const CONSUMER_GROUPS = Object.freeze([
  { topics: [JOB_EVENTS_TOPIC], groupSuffix: '' },
  { topics: [APPLICATION_EVENTS_TOPIC], groupSuffix: '-applications' },
]);

export async function startConsumer(pool) {
  const kafka = createKafka();
  const producer = createProducer(kafka);
  // Dùng để tạo topic và đo consumer lag cho metrics
  const admin = kafka.admin();

  async function sendToDlq(topic, message, err) {
    await producer.send({
      topic: `${topic}${DLQ_SUFFIX}`,
      messages: [
        {
          key: message.key,
          value: message.value,
          headers: {
            ...message.headers,
            [DLQ_ERROR_HEADER]: String(err?.message ?? err).slice(0, 1000),
            [DLQ_OFFSET_HEADER]: message.offset,
          },
        },
      ],
    });
  }

  await producer.connect();
  await admin.connect();
  await retryKafka('ensureTopics', () => ensureTopics(admin, Object.keys(HANDLERS)));

  const runners = [];
  for (const { topics, groupSuffix } of CONSUMER_GROUPS) {
    const groupId = `${config.kafka.groupId}${groupSuffix}`;
    if (groupSuffix) {
      for (const topic of topics) {
        await retryKafka('seedOffsets', () => seedOffsetsFromGroup(admin, config.kafka.groupId, groupId, topic));
      }
    }
    runners.push({
      groupId,
      topics,
      ...(await runConsumer(kafka, { pool, groupId, topics, sendToDlq })),
    });
  }
  logger.info({ consumers: runners.map(({ groupId, topics }) => ({ groupId, topics })) }, 'Kafka consumer đã chạy');

  return {
    isHealthy: () => runners.every((runner) => runner.isHealthy()),
    async fetchLag() {
      const lags = await Promise.all(runners.map(({ groupId, topics }) => fetchConsumerLag(admin, groupId, topics)));
      return lags.flat();
    },
    async stop() {
      for (const runner of runners) await runner.consumer.disconnect();
      await producer.disconnect();
      await admin.disconnect();
    },
  };
}

async function runConsumer(kafka, { pool, groupId, topics, sendToDlq }) {
  const consumer = kafka.consumer({ groupId });
  // kafkajs tự khởi động lại khi gặp lỗi tạm thời (restart=true). Lỗi không thể khởi động lại thì
  // consumer dừng mà process vẫn sống, service "chạy" nhưng không nhận event nữa: thoát để Docker
  // (restart: unless-stopped) dựng lại.
  let healthy = false;
  consumer.on(consumer.events.GROUP_JOIN, () => {
    healthy = true;
  });
  consumer.on(consumer.events.CRASH, ({ payload }) => {
    healthy = false;
    if (payload.restart) {
      logger.warn({ err: payload.error?.message, groupId }, 'Kafka consumer crash, kafkajs sẽ tự khởi động lại');
      return;
    }
    logger.fatal({ err: payload.error, groupId }, 'Kafka consumer crash không tự khởi động lại được, thoát process');
    process.exit(1);
  });
  consumer.on(consumer.events.DISCONNECT, () => {
    healthy = false;
  });

  await consumer.connect();
  // fromBeginning: lần đầu chạy phải đọc lại toàn bộ job.events để dựng đủ job_snapshots
  await retryKafka('subscribe', () => consumer.subscribe({ topics, fromBeginning: true }));
  await consumer.run({
    eachMessage: ({ topic, message, heartbeat }) =>
      processMessage({
        pool,
        topic,
        message,
        heartbeat,
        sendToDlq,
        backoffMs: config.kafka.retryBackoffMs,
      }),
  });
  return { consumer, isHealthy: () => healthy };
}

/**
 * Group `to` chưa commit offset nào cho topic thì chép offset của group `from` (nếu có). Chỉ chạy khi `to` chưa có
 * member (trước khi consumer của nó connect). Trả về true nếu đã chép.
 */
export async function seedOffsetsFromGroup(admin, from, to, topic) {
  const [target] = await admin.fetchOffsets({ groupId: to, topics: [topic] });
  if (target?.partitions.some((p) => Number(p.offset) >= 0)) return false;
  const [source] = await admin.fetchOffsets({ groupId: from, topics: [topic] });
  const partitions = (source?.partitions ?? []).filter((p) => Number(p.offset) >= 0);
  if (partitions.length === 0) return false;
  await admin.setOffsets({
    groupId: to,
    topic,
    partitions: partitions.map(({ partition, offset }) => ({
      partition,
      offset,
    })),
  });
  logger.info({ from, to, topic, partitions }, 'Đã chép offset từ consumer group cũ sang group mới');
  return true;
}
