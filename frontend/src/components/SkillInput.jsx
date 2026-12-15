import { useEffect, useId, useRef, useState } from "react";
import { useAuth } from "../auth/useAuth";
import { skillApi } from "../lib/skillApi";
import { inputClass } from "../lib/ui";

const DEBOUNCE_MS = 250;

/**
 * Ô nhập kỹ năng có gợi ý từ danh mục chuẩn, dùng chung cho form CV và form đăng tin.
 * Rời ô: cách viết khác của một kỹ năng đã biết được đổi sang tên chuẩn ("reactjs" -> "React"); tên gần giống
 * thì hỏi lại chứ không tự đổi (Java và JavaScript là hai kỹ năng khác nhau). Tên lạ vẫn dùng được.
 * Một ô ghi nhiều kỹ năng đã biết ("PostgreSQL/Redis") thì form tách ra mỗi kỹ năng một dòng.
 * API lỗi thì ô này hoạt động như ô gõ tự do; backend vẫn chuẩn hóa lại khi lưu và khi chấm điểm.
 *
 * onChange({ skill, skillId }): skillId chỉ có khi đã ứng với một kỹ năng trong danh mục.
 * onSplit([{ skill, skillId }, ...]): các kỹ năng ghi chung trong ô này.
 */
export default function SkillInput({ value, onChange, onSplit, label, placeholder, maxLength }) {
  const { getToken } = useAuth();
  const listId = useId();
  const [open, setOpen] = useState(false);
  const [options, setOptions] = useState([]);
  const [active, setActive] = useState(-1);
  const [notice, setNotice] = useState(null); // { from } đã đổi tên | { split } đã tách | { similar } hỏi lại
  const request = useRef(null);
  const latest = useRef(value);

  // Bỏ kết quả của lần gõ trước: trả lời chậm không được ghi đè chữ vừa gõ
  const cancel = () => {
    clearTimeout(request.current?.timer);
    request.current?.controller.abort();
    request.current = null;
  };
  useEffect(() => cancel, []);

  function run(delay, call, apply) {
    cancel();
    const controller = new AbortController();
    const timer = setTimeout(async () => {
      try {
        const result = await call(controller.signal);
        if (!controller.signal.aborted) apply(result);
      } catch {
        if (!controller.signal.aborted) setOptions([]);
      }
    }, delay);
    request.current = { controller, timer };
  }

  function emit(skill, skillId) {
    latest.current = skill;
    onChange({ skill, skillId });
  }

  function type(text) {
    emit(text, null);
    setNotice(null);
    setActive(-1);
    if (!text.trim()) {
      cancel();
      setOptions([]);
      setOpen(false);
      return;
    }
    run(DEBOUNCE_MS, (signal) => skillApi.search(text.trim(), getToken, signal), (found) => {
      setOptions(found);
      setActive(-1);
      setOpen(found.length > 0);
    });
  }

  function choose(option) {
    cancel();
    emit(option.title, option.id);
    setOptions([]);
    setOpen(false);
    setNotice(null);
  }

  function leave() {
    setOpen(false);
    const typed = latest.current.trim();
    // Chỉ kiểm tra khi người dùng vừa gõ (chọn từ danh sách hoặc chưa sửa gì thì không có yêu cầu nào đang chờ)
    if (!request.current || !typed) return;
    run(0, (signal) => skillApi.check(typed, getToken, signal), ({ match, parts = [], similar }) => {
      request.current = null;
      if (match) {
        emit(match.title, match.id);
        if (match.title.toLowerCase() !== typed.toLowerCase()) setNotice({ from: typed, to: match.title });
      } else if (parts.length > 1) {
        onSplit(parts.map(({ title, id }) => ({ skill: title, skillId: id })));
        setNotice({ split: typed, titles: parts.map((part) => part.title).join(", ") });
      } else if (similar.length > 0) {
        setNotice({ similar });
      }
    });
  }

  function onKeyDown(event) {
    if (!open) return;
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      event.preventDefault();
      const step = event.key === "ArrowDown" ? 1 : -1;
      setActive((i) => (i + step + options.length + (i < 0 && step < 0 ? 1 : 0)) % options.length);
    } else if (event.key === "Enter" && active >= 0) {
      event.preventDefault(); // chọn gợi ý, không gửi form
      choose(options[active]);
    } else if (event.key === "Escape") {
      setOpen(false);
    }
  }

  return (
    <div className="relative min-w-0 flex-1">
      <input
        role="combobox"
        aria-autocomplete="list"
        aria-expanded={open}
        aria-controls={listId}
        aria-activedescendant={open && active >= 0 ? `${listId}-${active}` : undefined}
        aria-label={label}
        autoComplete="off"
        value={value}
        onChange={(e) => type(e.target.value)}
        onKeyDown={onKeyDown}
        onBlur={leave}
        maxLength={maxLength}
        placeholder={placeholder}
        className={inputClass}
      />
      {open && (
        <ul
          id={listId}
          role="listbox"
          aria-label="Gợi ý kỹ năng"
          className="absolute z-20 mt-1 max-h-64 w-full overflow-auto rounded-lg border border-zinc-200 bg-white py-1 shadow-lg"
        >
          {options.map((option, index) => (
            <li
              key={option.id}
              id={`${listId}-${index}`}
              role="option"
              aria-selected={index === active}
              // mousedown: chọn trước khi ô mất focus
              onMouseDown={(e) => {
                e.preventDefault();
                choose(option);
              }}
              className={`cursor-pointer px-3 py-2 text-sm ${index === active ? "bg-brand-50" : "hover:bg-zinc-50"}`}
            >
              <span className="text-zinc-900">{option.title}</span>
              {option.titleEn && option.titleEn.toLowerCase() !== option.title.toLowerCase() && (
                <span className="ml-2 text-xs text-zinc-500">{option.titleEn}</span>
              )}
              {option.group && <span className="block text-xs text-zinc-400">{option.group}</span>}
            </li>
          ))}
        </ul>
      )}
      <div aria-live="polite">
        {notice?.from && (
          <p className="mt-1 text-xs text-zinc-500">
            Đã đổi “{notice.from}” thành tên chuẩn “{notice.to}”.
          </p>
        )}
        {notice?.split && (
          <p className="mt-1 text-xs text-zinc-500">
            Đã tách “{notice.split}” thành từng kỹ năng: {notice.titles}.
          </p>
        )}
        {notice?.similar && (
          <p className="mt-1 flex flex-wrap items-center gap-1.5 text-xs text-zinc-600">
            Có phải bạn muốn nhập:
            {notice.similar.map((option) => (
              <button
                key={option.id}
                type="button"
                onClick={() => choose(option)}
                className="rounded-full border border-brand-200 bg-brand-50 px-2 py-0.5 font-medium text-brand-700 hover:bg-brand-100"
              >
                {option.title}
              </button>
            ))}
            <button type="button" onClick={() => setNotice(null)} className="text-zinc-500 underline">
              Giữ nguyên
            </button>
          </p>
        )}
      </div>
    </div>
  );
}
