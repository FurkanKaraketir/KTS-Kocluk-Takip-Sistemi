const test = require("node:test");
const assert = require("node:assert/strict");
const { dayKey, dayBounds, toNum, summarizeDay, affectedDayKeys } = require("./stats");

test("dayKey uses Istanbul calendar day", () => {
  // 2026-11-17T21:30Z is 00:30 on the 18th in Istanbul.
  assert.equal(dayKey(new Date("2026-11-17T21:30:00Z")), "2026-11-18");
  assert.equal(dayKey(new Date("2026-11-17T20:59:59Z")), "2026-11-17");
  // Web stores date-input values as UTC midnight (03:00 Istanbul): same day.
  assert.equal(dayKey(new Date("2026-11-18T00:00:00Z")), "2026-11-18");
});

test("dayBounds is the half-open Istanbul day", () => {
  const { start, end } = dayBounds("2026-11-18");
  assert.equal(start.toISOString(), "2026-11-17T21:00:00.000Z");
  assert.equal(end.toISOString(), "2026-11-18T21:00:00.000Z");
});

test("toNum tolerates legacy strings", () => {
  assert.equal(toNum("45"), 45);
  assert.equal(toNum(12), 12);
  assert.equal(toNum("abc"), 0);
  assert.equal(toNum(undefined), 0);
});

test("summarizeDay sums per subject", () => {
  const out = summarizeDay("2026-11-18", [
    { dersAdi: "Matematik", toplamCalisma: 50, "çözülenSoru": 40 },
    { dersAdi: "Matematik", toplamCalisma: "10", "çözülenSoru": "5" },
    { dersAdi: "Fizik", toplamCalisma: 30, "çözülenSoru": 0 },
  ]);
  assert.deepEqual(out, {
    date: "2026-11-18",
    minutes: 90,
    questions: 45,
    studyCount: 3,
    bySubject: { Matematik: { minutes: 60, questions: 45 }, Fizik: { minutes: 30, questions: 0 } },
  });
});

test("affectedDayKeys covers moves between days", () => {
  const before = { timestamp: new Date("2026-11-16T09:00:00Z") };
  const after = { timestamp: new Date("2026-11-18T09:00:00Z") };
  assert.deepEqual(affectedDayKeys(before, after).sort(), ["2026-11-16", "2026-11-18"]);
  assert.deepEqual(affectedDayKeys(null, after), ["2026-11-18"]);
});
