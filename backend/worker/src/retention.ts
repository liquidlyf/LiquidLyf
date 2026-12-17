// Retention clean-up, cron 0 3 * * * = 09:00 Dhaka (phase-05 5.7; doc 03 §5; B6 = a, 13 Nov 2026):
//   - 90 days after a request closes (last updatedAt): delete private/contact, the donor phone
//     and message in its responses, and the request's notes and closing reason. Short names
//     ("Alice T."), blood group, area, dates and outcome stay, for history and statistics;
//   - inbox items (users/*/notifications) after 60 days;
//   - reports and the moderators' action log (adminLog, phase-07 7.4) after 1 year (doc 03 §5);
//   - D23: donors who can't give blood any more leave Find donors (see unlistIneligible).
// Old requests are walked in updatedAt order from a cursor kept in KV, so each is handled once.
// B37 (18 Dec 2026): at most MAX_WRITES documents changed a run, all parts together, so a big
// backlog can't take the run past the Free plan's 10 ms of CPU. The CPU follows the writes, not
// the documents read: an inbox item is 1 write, an unlisted donor 2 (profile and card), a closed
// request 2 + 1 per donor's reply. Without the cap a full backlog was ~2,000 documents, ~18 ms;
// with it, ~1-4 ms (benchmark, warm). The rest waits for the next day: deleted and unlisted
// documents leave the queries and the requests' cursor moves on, so nothing is handled twice.
// Personal data and Find donors come first; the inbox, the biggest part, takes what's left.
// Subrequests (50 a run): about 10 queries at most, their writes, the token.
import type { Env } from "./env";
import { deleteWrite, Firestore, fieldsOf, updateWrite, type FilterOp, type FsDoc } from "./firestore";
import { getAccessToken } from "./google-auth";

export const RETENTION_DAYS = { closedRequest: 90, inbox: 60, report: 365, adminLog: 365 };
export const PAGE = 100;       // docs per query, at most
export const MAX_WRITES = 300; // documents changed per run, all parts together (B37)
export const MAX_DONOR_AGE = 60; // firestore.rules canBeListed and the app's EligibilityRules.maxAge
export const CURSOR_KEY = "retention_cursor";
const UID = /^[A-Za-z0-9_-]{1,128}$/;
const DAY = 86_400_000;

interface Cursor { t: string; name: string }
/** Writes this run may still make (B37). Each part takes pages until it's used up. */
interface Budget { left: number }
export interface RetentionResult {
  requests: number; responses: number; inbox: number; reports: number; adminLog: number; unlisted: number;
}

export async function retention(env: Env, now = new Date()): Promise<RetentionResult> {
  const token = await getAccessToken(env, "cron");
  const fs = new Firestore(env, token);
  const out: RetentionResult = { requests: 0, responses: 0, inbox: 0, reports: 0, adminLog: 0, unlisted: 0 };
  const budget: Budget = { left: MAX_WRITES };
  await purgeClosedRequests(env, fs, now, out, budget);
  out.unlisted = await unlistIneligible(fs, now, budget);
  out.reports = await deleteOlderThan(fs, { collection: "reports" }, "createdAt",
    new Date(now.getTime() - RETENTION_DAYS.report * DAY), budget);
  out.adminLog = await deleteOlderThan(fs, { collection: "adminLog" }, "createdAt",
    new Date(now.getTime() - RETENTION_DAYS.adminLog * DAY), budget);
  out.inbox = await deleteOlderThan(fs, { collection: "notifications", allDescendants: true }, "createdAt",
    new Date(now.getTime() - RETENTION_DAYS.inbox * DAY), budget);
  console.log(JSON.stringify({ retention: out }));
  return out;
}

/** Writes that strip one closed request of its personal data. Pure. */
export function purgeWrites(fs: Firestore, d: FsDoc): { writes: unknown[]; responses: number } {
  const path = fs.pathOf(d.name);
  const r = fieldsOf(d);
  const donors = Object.keys(r.responders ?? {}).filter((u) => UID.test(u));
  return {
    responses: donors.length,
    writes: [
      deleteWrite(fs.docName(`${path}/private/contact`)),
      // Listed in the mask but not given a value = deleted. exists: never create a doc.
      updateWrite(d.name, ["notes", "closedReason"], {}, { exists: true }),
      ...donors.map((u) => updateWrite(fs.docName(`${path}/responses/${u}`), ["donorPhone", "message"], {}, { exists: true })),
    ],
  };
}

async function purgeClosedRequests(env: Env, fs: Firestore, now: Date, out: RetentionResult, budget: Budget) {
  const cutoff = new Date(now.getTime() - RETENTION_DAYS.closedRequest * DAY);
  let cursor = (await env.CACHE.get(CURSOR_KEY, "json")) as Cursor | null;
  while (budget.left > 0) {
    const limit = Math.min(PAGE, Math.ceil(budget.left / 2)); // 2 writes a request at least
    const docs = await fs.runQuery({
      collection: "requests",
      where: [["updatedAt", "LESS_THAN_OR_EQUAL", cutoff]],
      orderBy: [["updatedAt", "asc"], ["__name__", "asc"]],
      limit,
      select: ["status", "updatedAt", "responders"],
      ...(cursor ? { startAfter: [new Date(cursor.t), { ref: cursor.name }] } : {}),
    });
    if (docs.length === 0) break;
    const writes: unknown[] = [];
    let done = 0;
    for (const d of docs) {
      // OPEN past 90 days shouldn't exist (expiry closes them); leave it alone if it does (cost 1).
      const p = fieldsOf(d).status === "OPEN" ? null : purgeWrites(fs, d);
      const cost = p ? p.writes.length : 1;
      // The rest of the page waits for the next day. Only a run's very first request may go
      // over, so one with more replies than the whole budget can't hold up the queue.
      if (cost > budget.left && budget.left < MAX_WRITES) break;
      budget.left -= cost;
      done++;
      if (!p) continue;
      writes.push(...p.writes);
      out.requests++;
      out.responses += p.responses;
    }
    if (done === 0) break;
    for (let i = 0; i < writes.length; i += 500) await fs.batchWrite(writes.slice(i, i + 500));
    const last = docs[done - 1];
    const t = fieldsOf(last).updatedAt;
    cursor = { t: (t instanceof Date ? t : cutoff).toISOString(), name: last.name };
    await env.CACHE.put(CURSOR_KEY, JSON.stringify(cursor));
    if (done < docs.length || docs.length < limit) break;
  }
}

// D23 (the maintainer, 19 Nov 2026): only someone who can give blood is listed in Find donors.
// The rules check it when a donor lists themselves or changes their birth year or weight
// answer. This part unlists those who can't any more: over 60 ("this year minus the birth
// year" in UTC, like the rules and the app, so it happens on 1 January), and weight না
// listings made before D23. The over-60 query needs the users (showInDonorSearch, birthYear)
// index; the weight one is two equalities, which need none.
async function unlistIneligible(fs: Firestore, now: Date, budget: Budget): Promise<number> {
  const queries: [string, FilterOp, unknown][][] = [
    [["showInDonorSearch", "EQUAL", true], ["birthYear", "LESS_THAN", now.getUTCFullYear() - MAX_DONOR_AGE]],
    [["showInDonorSearch", "EQUAL", true], ["weightOk", "EQUAL", false]],
  ];
  let unlisted = 0;
  for (const where of queries) {
    while (budget.left >= 2) {
      // Unlisted docs drop out of the query, so each page starts from the top again.
      const limit = Math.min(PAGE, Math.floor(budget.left / 2)); // 2 writes a donor
      const docs = await fs.runQuery({ collection: "users", where, limit, select: ["__name__"] });
      if (docs.length === 0) break;
      const writes = docs.flatMap((d) => unlistWrites(fs, d.name));
      await fs.commit(writes);
      budget.left -= writes.length;
      unlisted += docs.length;
      if (docs.length < limit) break;
    }
  }
  return unlisted;
}

/**
 * One donor leaves the list, as the app's own unlist batch does: showInDonorSearch false and
 * the public card deleted, in one commit so they can't come apart. `available` stays. Pure.
 */
export function unlistWrites(fs: Firestore, userName: string): unknown[] {
  const uid = fs.pathOf(userName).split("/")[1];
  return [
    updateWrite(userName, ["showInDonorSearch"], { showInDonorSearch: false }, { exists: true }, ["updatedAt"]),
    deleteWrite(fs.docName(`donors/${uid}`)),
  ];
}

async function deleteOlderThan(fs: Firestore, from: { collection: string; allDescendants?: boolean },
  field: string, cutoff: Date, budget: Budget): Promise<number> {
  let deleted = 0;
  while (budget.left > 0) {
    const limit = Math.min(PAGE, budget.left);
    const docs = await fs.runQuery({
      ...from, where: [[field, "LESS_THAN_OR_EQUAL", cutoff]], orderBy: [[field, "asc"]], limit, select: ["__name__"],
    });
    if (docs.length === 0) break;
    const results = await fs.batchWrite(docs.map((d) => deleteWrite(d.name)));
    budget.left -= docs.length;
    deleted += results.filter((r) => r.ok).length;
    if (docs.length < limit) break;
  }
  return deleted;
}
