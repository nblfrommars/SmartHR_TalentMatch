import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import AccountLayout from "../components/AccountLayout";
import Badge from "../components/Badge";
import { Empty, ErrorBox, Loading } from "../components/PageState";
import { aiApi, scorePercent, scoreTone } from "../lib/aiApi";
import { ApiError } from "../lib/api";
import { shortId } from "../lib/format";
import { jobApi } from "../lib/jobApi";

function errorMessage(error) {
  if (error instanceof ApiError && error.status === 404) {
    return "Tin này chưa được hệ thống AI xử lý (thường mất vài giây sau khi đăng). Thử tải lại sau.";
  }
  if (error instanceof ApiError && error.status === 403) return "Bạn không có quyền dùng chức năng này.";
  return "Không tải được danh sách ứng viên phù hợp.";
}

/** HR: CV phù hợp với một tin (ai-matching). Chỉ gồm CV mà ứng viên cho phép nhà tuyển dụng tìm thấy. */
export default function HrMatches() {
  const { id } = useParams();
  const { getToken } = useAuth();
  const [state, setState] = useState({ loading: true, error: null, job: null, items: [] });
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let active = true;
    Promise.all([jobApi.get(id, getToken), aiApi.searchCandidates(id, getToken)])
      .then(([job, result]) => active && setState({ loading: false, error: null, job, items: result.items || [] }))
      .catch((error) => active && setState({ loading: false, error, job: null, items: [] }));
    return () => {
      active = false;
    };
  }, [id, getToken, reloadKey]);

  const reload = () => {
    setState((s) => ({ ...s, loading: true, error: null }));
    setReloadKey((k) => k + 1);
  };

  return (
    <AccountLayout
      title="Ứng viên phù hợp"
      subtitle={state.job ? state.job.title : undefined}
      actions={
        <Link to="/hr/jobs" className="text-sm font-medium text-brand-600 hover:underline">
          ‹ Về danh sách tin
        </Link>
      }
    >
      {state.loading && <Loading label="Đang tìm ứng viên phù hợp..." />}
      {!state.loading && state.error && <ErrorBox message={errorMessage(state.error)} onRetry={reload} />}
      {!state.loading && !state.error && state.items.length === 0 && (
        <Empty
          title="Chưa có ứng viên phù hợp"
          hint="Chỉ hiện ứng viên đã bật “Cho phép nhà tuyển dụng tìm thấy hồ sơ”. Thử lại sau khi có thêm hồ sơ."
        />
      )}
      {!state.loading && state.items.length > 0 && (
        <ul className="space-y-3">
          {state.items.map((item) => {
            const c = item.candidate || {};
            return (
              <li key={item.cvId} className="rounded-xl border border-zinc-200 bg-white p-4 shadow-card">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <p className="font-semibold text-zinc-900">
                      Ứng viên <span className="font-mono text-sm">#{shortId(item.cvId)}</span>
                    </p>
                    <p className="text-sm text-zinc-500">
                      {[
                        c.years_experience != null ? `${c.years_experience} năm kinh nghiệm` : null,
                        c.headline,
                      ]
                        .filter(Boolean)
                        .join(" · ")}
                    </p>
                  </div>
                  <Badge tone={scoreTone(item.score)}>Phù hợp {scorePercent(item.score)}%</Badge>
                </div>
                {item.explanation?.matchSummary && (
                  <p className="mt-2 text-sm text-zinc-700">{item.explanation.matchSummary}</p>
                )}
                {item.explanation?.matchedSkills?.length > 0 && (
                  <p className="mt-2 text-xs text-zinc-600">
                    <span className="font-medium text-zinc-700">Kỹ năng khớp: </span>
                    {item.explanation.matchedSkills.map((skill) => (
                      <Badge key={skill} tone="success" className="mr-1">
                        {skill}
                      </Badge>
                    ))}
                  </p>
                )}
                {item.explanation?.missingSkills?.length > 0 && (
                  <p className="mt-1 text-xs text-zinc-600">
                    <span className="font-medium text-zinc-700">Còn thiếu: </span>
                    {item.explanation.missingSkills.join(", ")}
                  </p>
                )}
              </li>
            );
          })}
        </ul>
      )}
      <p className="mt-4 text-xs text-zinc-400">
        Hệ thống chỉ hiện mã ứng viên. Muốn liên hệ, hãy chờ ứng viên ứng tuyển vào tin của bạn.
      </p>
    </AccountLayout>
  );
}
