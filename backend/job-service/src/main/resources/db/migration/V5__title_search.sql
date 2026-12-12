-- Tìm kiếm theo từ khóa: chỉ xét tên tin, không phân biệt hoa thường và dấu tiếng Việt,
-- và từ khóa phải khớp từ đầu một từ (tìm "AI" không ra "TailwindCSS", tìm "dev" vẫn ra "Developer").
create extension if not exists unaccent;

-- unaccent() mặc định là STABLE nên không dùng được trong index: gọi bản có chỉ rõ từ điển và
-- đánh dấu IMMUTABLE (cách làm phổ biến, an toàn khi không đổi từ điển unaccent)
create or replace function search_normalize(t text) returns text
    language sql immutable parallel safe
as $$ select lower(public.unaccent('public.unaccent'::regdictionary, t)) $$;

-- whole_word = true: từ khóa phải là nguyên một từ (dùng cho từ khóa rất ngắn như AI, Go, QA, C#)
create or replace function title_matches(title text, keyword text, whole_word boolean) returns boolean
    language sql immutable parallel safe
as $$
    select search_normalize(title) ~ (
        '(^|[^[:alnum:]])'
        || regexp_replace(search_normalize(keyword), '([\\.^$*+?()\[\]{}|-])', '\\\1', 'g')
        || case when whole_word then '($|[^[:alnum:]])' else '' end)
$$;

create index if not exists idx_jobs_title_search on jobs using gin (search_normalize(title) gin_trgm_ops);
