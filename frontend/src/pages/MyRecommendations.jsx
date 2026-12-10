import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import AccountLayout from "../components/AccountLayout";
import Badge from "../components/Badge";
import { ButtonLink } from "../components/Form";
import { Empty, ErrorBox, Loading } from "../components/PageState";
import { aiApi, scorePercent, scoreTone } from "../lib/aiApi";
import { ApiError } from "../lib/api";
import { applicationApi } from "../lib/applicationApi";

function loadError(error) {
  if (error instanceof ApiError && error.status === 404) return "cv";
  return null;
}

function SkillList({ label, skills, tone }) {
  if (!skills?.length) return null;
  return (
    <p className="text-xs text-zinc-600">
      <span className="font-medium text-zinc-700">{label}: </span>
      {skills.map((skill) => (
        <Badge key={skill} tone={tone} className="mr-1">
          {skill}
        </Badge>
      ))}
    </p>
  );
}

/** Việc làm do ai-matching gợi ý theo CV của ứng viên. */
export default function MyRecommendations() {
  const { user, getToken } = useAuth();
  const [state, setState] = useState({ loading: true, error: null, data: null });
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (!user?.id) return undefined;
    let active = true;
    // Bỏ các tin đã ứng tuyển (đơn chưa rút) khỏi gợi ý. Không lấy được danh sách đơn thì vẫn gợi ý bình thường
    applicationApi
      .mine(getToken)
      .then((apps) =>
        (Array.isArray(apps) ? apps : apps?.content || [])
          .filter((app) => app.status !== "WITHDRAWN")
          .map((app) => app.jobId),
      )
      .catch(() => [])
      .then((excludeJobIds) => aiApi.recommendJobs(user.id, getToken, { excludeJobIds }))
      .then((data) => active && setState({ loading: false, error: null, data }))
      .catch((error) => active && setState({ loading: false, error, data: null }));
    return () => {
      active = false;
    };
  }, [user?.id, getToken, reloadKey]);

  const reload = () => {
    setState((s) => ({ ...s, loading: true, error: null }));
    setReloadKey((k) => k + 1);
  };

  const items = state.data?.items || [];
  return (
    <AccountLayout title="Việc làm gợi ý" subtitle="Xếp theo mức độ phù hợp với hồ sơ CV của bạn">
      {state.loading && <Loading label="Đang tìm việc làm phù hợp..." />}
      {!state.loading && state.error && loadError(state.error) === "cv" && (
        <Empty
          title="Chưa có dữ liệu CV để gợi ý"
          hint="Hãy tạo hoặc cập nhật Hồ sơ CV. Sau vài giây hệ thống sẽ có gợi ý cho bạn."
          action={<ButtonLink to="/me/cv">Cập nhật hồ sơ CV</ButtonLink>}
        />
      )}
      {!state.loading && state.error && loadError(state.error) !== "cv" && (
        <ErrorBox message="Không tải được gợi ý việc làm." onRetry={reload} />
      )}
      {!state.loading && state.data && (
        <>
          {state.data.notice && (
            <p className="mb-4 rounded-lg bg-amber-50 p-3 text-sm text-amber-800">
              {state.data.notice} <Link to="/me/cv" className="font-semibold underline">Bổ sung hồ sơ</Link>
            </p>
          )}
          {items.length === 0 ? (
            <Empty title="Chưa có việc làm phù hợp" hint="Thử bổ sung kỹ năng trong hồ sơ CV, hoặc quay lại sau." />
          ) : (
            <ul className="space-y-3">
              {items.map((item) => (
                <li key={item.jobId} className="rounded-xl border border-zinc-200 bg-white p-4 shadow-card">
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div>
                      <Link to={`/jobs/${item.jobId}`} className="text-lg font-bold text-zinc-900 hover:text-brand-600">
                        {item.job?.title || "Tin tuyển dụng"}
                      </Link>
                      <p className="text-sm text-zinc-500">
                        {[item.job?.company_name, item.job?.location_name].filter(Boolean).join(" · ")}
                      </p>
                    </div>
                    <Badge tone={scoreTone(item.score)}>Phù hợp {scorePercent(item.score)}%</Badge>
                  </div>
                  {item.explanation?.matchSummary && (
                    <p className="mt-2 text-sm text-zinc-700">{item.explanation.matchSummary}</p>
                  )}
                  <div className="mt-2 space-y-1">
                    <SkillList label="Kỹ năng khớp" skills={item.explanation?.matchedSkills} tone="success" />
                    <SkillList label="Còn thiếu" skills={item.explanation?.missingSkills} tone="neutral" />
                  </div>
                  {item.explanation?.suggestion && (
                    <p className="mt-2 text-xs text-zinc-500">Gợi ý: {item.explanation.suggestion}</p>
                  )}
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </AccountLayout>
  );
}
