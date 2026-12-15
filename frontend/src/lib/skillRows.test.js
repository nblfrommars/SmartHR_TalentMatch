import { describe, expect, it } from "vitest";
import { skillRow, splitRow } from "./skillRows";

const PARTS = [
  { skill: "PostgreSQL", skillId: 1 },
  { skill: "Redis", skillId: 2 },
];

describe("splitRow", () => {
  it("mỗi kỹ năng một dòng, giữ số năm và vị trí của dòng gốc", () => {
    const java = skillRow({ skill: "Java", skillId: 9, years: "5" });
    const both = skillRow({ skill: "PostgreSQL/Redis", skillId: null, years: "3" });
    const docker = skillRow({ skill: "Docker", skillId: 8, years: "1" });
    const rows = splitRow([java, both, docker], both.key, PARTS);
    expect(rows.map((r) => [r.skill, r.skillId, r.years])).toEqual([
      ["Java", 9, "5"],
      ["PostgreSQL", 1, "3"],
      ["Redis", 2, "3"],
      ["Docker", 8, "1"],
    ]);
    expect(rows[1].key).toBe(both.key);
    expect(new Set(rows.map((r) => r.key)).size).toBe(4);
  });

  it("không thêm kỹ năng đã có ở dòng khác", () => {
    const redis = skillRow({ skill: "redis", years: "2" });
    const both = skillRow({ skill: "PostgreSQL/Redis", years: "3" });
    expect(splitRow([redis, both], both.key, PARTS).map((r) => r.skill)).toEqual(["redis", "PostgreSQL"]);
  });

  it("dòng đã bị xóa trong lúc chờ thì giữ nguyên", () => {
    const java = skillRow({ skill: "Java" });
    expect(splitRow([java], -1, PARTS)).toEqual([java]);
  });
});
