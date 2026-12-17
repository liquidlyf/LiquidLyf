// Retention clean-up (B6 = a): what is stripped, what stays, and the cursor.
import { afterEach, beforeEach, describe, expect, test, vi } from "vitest";
import { retention, CURSOR_KEY, MAX_WRITES, PAGE, RETENTION_DAYS } from "../src/retention";
import { docName, fakeGoogle, makeEnv, requestRest, resetCaches } from "./helpers";

const NOW = new Date("2026-11-20T03:00:00Z");
const daysAgo = (d: number) => new Date(NOW.getTime() - d * 86_400_000);
const closed = (rid: string, o: Record<string, unknown> = {}) => ({
  name: docName(`requests/${rid}`),
  ...requestRest({ status: "FULFILLED", updatedAt: daysAgo(100), responders: { bob: { status: "DONATED" }, carol: { status: "OFFERED" } }, ...o }),
});

describe("retention", () => {
  beforeEach(() => resetCaches());
  afterEach(() => vi.unstubAllGlobals());

  test("a request closed > 90 days ago loses contact, phones, messages, notes and closing reason; names stay", async () => {
    const calls = await fakeGoogle({ query: (q) => q.from[0].collectionId === "requests" ? [closed("r1")] : [] });
    const env = await makeEnv();
    const out = await retention(env, NOW);
    expect(out).toMatchObject({ requests: 1, responses: 2 });

    const q = calls.queries[0];
    expect(JSON.stringify(q.where)).toContain(daysAgo(RETENTION_DAYS.closedRequest).toISOString());
    const writes = calls.batches[0];
    expect(writes).toContainEqual({ delete: docName("requests/r1/private/contact") });
    const reqWrite = writes.find((w: any) => w.update?.name === docName("requests/r1"));
    expect(reqWrite.updateMask.fieldPaths).toEqual(["notes", "closedReason"]);
    expect(reqWrite.update.fields).toEqual({}); // in the mask, no value: deleted
    expect(reqWrite.currentDocument).toEqual({ exists: true });
    for (const u of ["bob", "carol"]) {
      const w = writes.find((x: any) => x.update?.name === docName(`requests/r1/responses/${u}`));
      expect(w.updateMask.fieldPaths).toEqual(["donorPhone", "message"]);
      expect(w.update.fields).toEqual({});
    }
    // Nothing touches names, updatedAt or the responders map.
    expect(JSON.stringify(writes)).not.toMatch(/requesterDisplayName|donorDisplayName|updatedAt|responders/);
    // The cursor moves past this request.
    expect(JSON.parse((env.CACHE as any).store.get(CURSOR_KEY))).toEqual({ t: daysAgo(100).toISOString(), name: docName("requests/r1") });
  });

  test("the next run starts after the cursor", async () => {
    const calls = await fakeGoogle();
    const env = await makeEnv();
    await env.CACHE.put(CURSOR_KEY, JSON.stringify({ t: daysAgo(100).toISOString(), name: docName("requests/r1") }));
    await retention(env, NOW);
    expect(calls.queries[0].startAt).toEqual({
      values: [{ timestampValue: daysAgo(100).toISOString() }, { referenceValue: docName("requests/r1") }], before: false,
    });
  });

  test("an OPEN request is never stripped", async () => {
    const calls = await fakeGoogle({ query: (q) => q.from[0].collectionId === "requests" ? [closed("r1", { status: "OPEN" })] : [] });
    const out = await retention(await makeEnv(), NOW);
    expect(out.requests).toBe(0);
    expect(calls.batches.flat()).toHaveLength(0);
  });

  test("inbox items after 60 days (all users), reports and the admin log after 1 year: deleted", async () => {
    const calls = await fakeGoogle({
      query: (q) => q.from[0].collectionId === "notifications" ? [{ name: docName("users/u1/notifications/n1"), fields: {}, updateTime: "x" }]
        : q.from[0].collectionId === "reports" ? [{ name: docName("reports/a_r1"), fields: {}, updateTime: "x" }]
        : q.from[0].collectionId === "adminLog" ? [{ name: docName("adminLog/l1"), fields: {}, updateTime: "x" }] : [],
    });
    const out = await retention(await makeEnv(), NOW);
    expect(out).toMatchObject({ inbox: 1, reports: 1, adminLog: 1 });
    const logQuery = calls.queries.find((q) => q.from[0].collectionId === "adminLog");
    expect(logQuery.from[0].allDescendants).toBe(false);
    expect(JSON.stringify(logQuery.where)).toContain(daysAgo(365).toISOString());
    const inboxQuery = calls.queries.find((q) => q.from[0].collectionId === "notifications");
    expect(inboxQuery.from[0].allDescendants).toBe(true);
    expect(JSON.stringify(inboxQuery.where)).toContain(daysAgo(60).toISOString());
    const reportQuery = calls.queries.find((q) => q.from[0].collectionId === "reports");
    expect(JSON.stringify(reportQuery.where)).toContain(daysAgo(365).toISOString());
    expect(calls.batches.flat()).toEqual([{ delete: docName("reports/a_r1") }, { delete: docName("adminLog/l1") },
      { delete: docName("users/u1/notifications/n1") }]); // B37: the inbox, the biggest part, goes last
  });

  describe("D23: donors who can't give blood leave Find donors", () => {
    const user = (uid: string) => ({ name: docName(`users/${uid}`), fields: {}, updateTime: "x" });
    const usersQuery = (q: any, field: string) =>
      q.from[0].collectionId === "users" && JSON.stringify(q.where).includes(`"${field}"`);

    test("over 60 (UTC year) and weight না: the profile update and the card delete go in one commit each", async () => {
      const calls = await fakeGoogle({
        query: (q) => usersQuery(q, "birthYear") ? [user("old1")] : usersQuery(q, "weightOk") ? [user("light1")] : [],
      });
      const out = await retention(await makeEnv(), NOW);
      expect(out.unlisted).toBe(2);

      const [age, weight] = calls.queries.filter((q) => q.from[0].collectionId === "users");
      expect(age.where.compositeFilter.filters).toEqual([
        { fieldFilter: { field: { fieldPath: "showInDonorSearch" }, op: "EQUAL", value: { booleanValue: true } } },
        { fieldFilter: { field: { fieldPath: "birthYear" }, op: "LESS_THAN", value: { integerValue: "1966" } } }, // 2026 − 60
      ]);
      expect(weight.where.compositeFilter.filters[1]).toEqual(
        { fieldFilter: { field: { fieldPath: "weightOk" }, op: "EQUAL", value: { booleanValue: false } } });

      expect(calls.writes).toHaveLength(2);
      for (const [i, uid] of ["old1", "light1"].entries()) {
        expect(calls.writes[i]).toEqual([
          {
            update: { name: docName(`users/${uid}`), fields: { showInDonorSearch: { booleanValue: false } } },
            updateMask: { fieldPaths: ["showInDonorSearch"] },
            updateTransforms: [{ fieldPath: "updatedAt", setToServerValue: "REQUEST_TIME" }],
            currentDocument: { exists: true }, // never creates a profile
          },
          { delete: docName(`donors/${uid}`) },
        ]);
      }
      expect(JSON.stringify(calls.writes)).not.toContain("available"); // availability stays as it was
    });

    test("nobody to unlist: no commit; an endless list stops at the run's budget (B37)", async () => {
      let calls = await fakeGoogle();
      expect((await retention(await makeEnv(), NOW)).unlisted).toBe(0);
      expect(calls.writes).toHaveLength(0);

      resetCaches();
      vi.unstubAllGlobals();
      const page = (p: string, q: any) => Array.from({ length: q.limit }, (_, i) => user(`${p}${i}`));
      calls = await fakeGoogle({ query: (q) => usersQuery(q, "birthYear") ? page("o", q) : usersQuery(q, "weightOk") ? page("w", q) : [] });
      expect((await retention(await makeEnv(), NOW)).unlisted).toBe(150); // 300 writes (profile + card); the rest the next day
      expect(calls.queries.filter((q) => q.from[0].collectionId === "users").map((q) => q.limit)).toEqual([100, 50]); // weight waits too
      expect(calls.writes.map((w) => w.length)).toEqual([200, 100]);
    });
  });

  describe("B37: at most MAX_WRITES documents changed a run, the rest the next day", () => {
    // A backlog that drains like Firestore's: each query returns up to its limit from what's left.
    const kind = (q: any) => q.from[0].collectionId === "users"
      ? (JSON.stringify(q.where).includes('"birthYear"') ? "age" : "weight") : q.from[0].collectionId;
    const donors = (n: number) => Object.fromEntries(Array.from({ length: n }, (_, i) => [`d${i}`, { status: "DONATED" }]));
    const backlog = (left: Record<string, number>, repliesPerRequest = 0) => {
      let n = 0;
      return (q: any) => {
        const k = kind(q);
        const take = Math.min(q.limit, left[k] ?? 0);
        left[k] = (left[k] ?? 0) - take;
        return Array.from({ length: take }, () => k === "requests" ? closed(`r${n++}`, { responders: donors(repliesPerRequest) })
          : { name: docName(k === "age" || k === "weight" ? `users/u${n++}` : `x/${n++}`), fields: {}, updateTime: "x" });
      };
    };
    const writesOf = (calls: Awaited<ReturnType<typeof fakeGoogle>>) => calls.batches.flat().length + calls.writes.flat().length;

    test("a big backlog: personal data and Find donors first, the inbox last; every run makes 300 writes at most", async () => {
      expect([MAX_WRITES, PAGE]).toEqual([300, 100]);
      const left = { requests: 120, age: 30, weight: 5, reports: 500, adminLog: 10, notifications: 1000 };
      const calls = await fakeGoogle({ query: backlog(left) });
      const env = await makeEnv();
      const runs = [];
      for (let day = 0; day < 8; day++) {
        const [q0, w0] = [calls.queries.length, writesOf(calls)];
        runs.push(await retention(env, NOW));
        const qs = calls.queries.slice(q0);
        expect(qs.every((q) => q.limit >= 1 && q.limit <= PAGE)).toBe(true); // never "no limit"
        expect(qs.length).toBeLessThanOrEqual(10);                            // subrequests: far below 50
        expect(writesOf(calls) - w0).toBeLessThanOrEqual(MAX_WRITES);
      }
      // Day 1: the requests (2 writes each), then the over-60s (profile + card) use the 300 up.
      expect(runs[0]).toEqual({ requests: 120, responses: 0, unlisted: 30, reports: 0, adminLog: 0, inbox: 0 });
      expect(runs[1]).toMatchObject({ requests: 0, unlisted: 5, reports: 290, adminLog: 0, inbox: 0 });
      expect(runs[2]).toMatchObject({ reports: 210, adminLog: 10, inbox: 80 });
      expect(runs.slice(3).map((r) => r.inbox)).toEqual([300, 300, 300, 20, 0]);
      // Nothing lost: every old document was handled exactly once.
      expect(Object.values(left).every((v) => v === 0)).toBe(true);
      const total = (k: keyof (typeof runs)[0]) => runs.reduce((sum, r) => sum + r[k], 0);
      expect([total("requests"), total("unlisted"), total("reports"), total("adminLog"), total("inbox")]).toEqual([120, 35, 500, 10, 1000]);
    });

    test("once the 300 are used, the parts after it make no query at all", async () => {
      const calls = await fakeGoogle({ query: backlog({ requests: 1000 }) });
      expect(await retention(await makeEnv(), NOW)).toMatchObject({ requests: 150, unlisted: 0, inbox: 0 });
      expect(calls.queries.map((q) => [kind(q), q.limit])).toEqual([["requests", 100], ["requests", 50]]);
    });

    test("requests with 5 donors' replies are 7 writes each: 42 a run; the cursor stops before the 43rd", async () => {
      const calls = await fakeGoogle({ query: backlog({ requests: 100 }, 5) });
      const env = await makeEnv();
      expect(await retention(env, NOW)).toMatchObject({ requests: 42, responses: 210 });
      expect(writesOf(calls)).toBe(294);
      expect(JSON.parse((env.CACHE as any).store.get(CURSOR_KEY)).name).toBe(docName("requests/r41"));
      // The 6 writes left go to the other parts: 3 donors to unlist, then 6 deletes.
      expect(calls.queries.filter((q) => kind(q) !== "requests").map((q) => [kind(q), q.limit]))
        .toEqual([["age", 3], ["weight", 3], ["reports", 6], ["adminLog", 6], ["notifications", 6]]);
    });

    test("a request with more replies than the whole budget still goes, alone, at the start of a run", async () => {
      const calls = await fakeGoogle({ query: backlog({ requests: 3, notifications: 5 }, 400) });
      const env = await makeEnv();
      expect(await retention(env, NOW)).toMatchObject({ requests: 1, responses: 400, inbox: 0 });
      expect(writesOf(calls)).toBe(402);
      expect(JSON.parse((env.CACHE as any).store.get(CURSOR_KEY)).name).toBe(docName("requests/r0"));
    });

    test("a run with little to do asks each part once, as before", async () => {
      const calls = await fakeGoogle({ query: backlog({ requests: 2, notifications: 3 }) });
      expect(await retention(await makeEnv(), NOW)).toMatchObject({ requests: 2, inbox: 3 });
      expect(calls.queries.map(kind)).toEqual(["requests", "age", "weight", "reports", "adminLog", "notifications"]);
      expect(calls.queries.map((q) => q.limit)).toEqual([100, 100, 100, 100, 100, 100]);
    });
  });
});
