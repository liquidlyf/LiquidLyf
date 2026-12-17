// LiquidLyf escalation backup (phase-05 task 5.8, doc 10 §6.4). Google Apps Script, on the
// project account liquidlyf@gmail.com. Paste into the Apps Script file "Backup".
//
// Every 10 minutes it looks for OPEN requests overdue by more than 10 minutes, which happens only
// if the Worker's 5-minute sweep is down or behind, and runs the very same escalation:
// LiquidLyf.sweepSteps is the Worker's own code (Shared.js). Claims carry the doc's updateTime,
// so the Worker and this backup never alert twice for one tier.
//
// Its own service-account key (liquidlyf-backup), in the script property GCP_SA_JSON.
// Setup and key rotation: backend/apps-script/README.md.
//
// Google's own temporary errors (B38, 18 Dec 2026): "a server error occurred", "...while reading
// from storage" (DEADLINE_EXCEEDED, INTERNAL), 429 and 5xx answers. Each call is tried once more
// after RETRY_AFTER_MS; a run that still fails is counted, and fails (so Apps Script emails the
// owner) only on the FAIL_AFTER_RUNS-th run in a row. Anything else fails at once, as before: no
// key or a bad one, a key for another project, a missing role (403), a disabled API.

var PROJECT_ID = "liquidlyf-app";
var ESCALATION_MINUTES = { CRITICAL: 15, URGENT: 30, PLANNED: 120 }; // = wrangler.jsonc (a test checks)
var DAILY_ALERT_CAP = 5;                                              // = wrangler.jsonc (a test checks)
var OVERDUE_MINUTES = 10;
var EVERY_MINUTES = 10;   // overdue + every <= 20 min: the phase-05 acceptance limit
var TOKEN_CACHE_KEY = "gcp_token";
var RETRY_AFTER_MS = 3000;
var FAIL_AFTER_RUNS = 3;                       // x EVERY_MINUTES: 30 min of Google errors
var FAILED_RUNS_KEY = "FAILED_RUNS_IN_A_ROW";  // script property, kept by the script itself
var TEMPORARY = /server error occurred|try again|DEADLINE_EXCEEDED|UNAVAILABLE|\bINTERNAL\b|Unexpected error|too many LockService operations|Address unavailable|DNS error|Timeout|timed out|Service (error|unavailable)/i;

/** The time trigger's handler. */
function backupSweep() {
  var props = null;
  try {
    props = readProperties_();
    var lock = retry_(function () { return LockService.getScriptLock(); });
    if (!retry_(function () { return lock.tryLock(5000); })) {
      console.log(JSON.stringify({ backupSweep: "previous run still going" }));
      return null;
    }
    var out;
    try {
      out = runSweep_(config_(props), new Date());
    } finally {
      try { lock.releaseLock(); } catch (e) { /* Apps Script releases it when the run ends */ }
    }
    console.log(JSON.stringify({ backupSweep: out }));
    clearFailedRuns_(props);
    return out;
  } catch (e) {
    return failedRun_(e, props);
  }
}

/** Run once by hand after pasting the files: checks the key, then installs the 10-minute trigger. */
function setup() {
  var cfg = config_(readProperties_());
  var token = accessToken_(cfg);
  perform_(cfg, token, { op: "query", query: { collection: "requests", limit: 1, select: ["status"] } });
  PropertiesService.getScriptProperties().deleteProperty(FAILED_RUNS_KEY); // a fresh start
  removeTrigger();
  ScriptApp.newTrigger("backupSweep").timeBased().everyMinutes(EVERY_MINUTES).create();
  console.log("OK: the key works for " + cfg.projectId + ". backupSweep now runs every " + EVERY_MINUTES + " minutes.");
}

/** Stops the backup (for example before deleting its key). */
function removeTrigger() {
  ScriptApp.getProjectTriggers().forEach(function (t) {
    if (t.getHandlerFunction() === "backupSweep") ScriptApp.deleteTrigger(t);
  });
}

// ---------------------------------------------------------------- internals

/**
 * A run that threw. One of Google's temporary errors is counted in a script property and stays
 * quiet until the FAIL_AFTER_RUNS-th run in a row; anything else is thrown at once. If even the
 * properties didn't answer, the run can't count and stays quiet: a problem that lasts is counted
 * as soon as they answer again.
 */
function failedRun_(e, props) {
  if (!isTemporary_(e)) throw e;
  if (props === null) {
    console.warn(JSON.stringify({ backupSweep: "Google error", error: message_(e), failedRunsInARow: "unknown" }));
    return null;
  }
  var n = (Number(props[FAILED_RUNS_KEY]) || 0) + 1;
  try {
    retry_(function () { PropertiesService.getScriptProperties().setProperty(FAILED_RUNS_KEY, String(n)); });
  } catch (ignored) { /* not saved: the next failed run counts from the last saved number */ }
  console.warn(JSON.stringify({ backupSweep: "Google error", error: message_(e), failedRunsInARow: n }));
  if (n >= FAIL_AFTER_RUNS) {
    throw new Error("Google errors in " + n + " runs in a row (" + n * EVERY_MINUTES + " min). Last: " + message_(e));
  }
  return null;
}

function clearFailedRuns_(props) {
  var n = Number(props[FAILED_RUNS_KEY]) || 0;
  if (!n) return;
  try {
    retry_(function () { PropertiesService.getScriptProperties().deleteProperty(FAILED_RUNS_KEY); });
    console.log(JSON.stringify({ backupSweep: "back to normal after " + n + " failed runs" }));
  } catch (ignored) { /* the next good run clears it */ }
}

/** Runs fn; after one of Google's temporary errors, waits RETRY_AFTER_MS and runs it once more. */
function retry_(fn) {
  try {
    return fn();
  } catch (e) {
    if (!isTemporary_(e)) throw e;
    Utilities.sleep(RETRY_AFTER_MS);
    return fn();
  }
}

/** Our HTTP errors say whether they're temporary; Apps Script's own are known by their message. */
function isTemporary_(e) {
  if (e && typeof e.temporary === "boolean") return e.temporary;
  return TEMPORARY.test(message_(e));
}

function message_(e) {
  return String((e && e.message) || e);
}

/** An HTTP error. 429, 5xx and Firestore's retryable codes are temporary. */
function httpError_(what, code, status) {
  var e = new Error((what + " " + code + " " + (status || "")).trim());
  e.temporary = code === 429 || code >= 500 ||
    /^(ABORTED|UNAVAILABLE|DEADLINE_EXCEEDED|INTERNAL|RESOURCE_EXHAUSTED)$/.test(status || "");
  return e;
}

/** UrlFetchApp.fetch, tried once more when it fails for a moment or Google answers 429 or 5xx. */
function fetch_(url, params) {
  for (var attempt = 1; ; attempt++) {
    try {
      var res = UrlFetchApp.fetch(url, params);
      var code = res.getResponseCode();
      if (attempt === 2 || (code !== 429 && code < 500)) return res;
    } catch (e) {
      if (attempt === 2 || !isTemporary_(e)) throw e;
    }
    Utilities.sleep(RETRY_AFTER_MS);
  }
}

/** All script properties in one read (each read is a call to Google's storage). */
function readProperties_() {
  return retry_(function () { return PropertiesService.getScriptProperties().getProperties(); });
}

/** The token cache only saves time: when Google's cache errs, carry on without it. */
function cacheGet_(key) {
  try {
    return retry_(function () { return CacheService.getScriptCache().get(key); });
  } catch (e) {
    if (!isTemporary_(e)) throw e;
    console.warn(JSON.stringify({ backupSweep: "token cache skipped", error: message_(e) }));
    return null;
  }
}

function cachePut_(key, value, seconds) {
  try {
    retry_(function () { CacheService.getScriptCache().put(key, value, seconds); });
  } catch (e) {
    if (!isTemporary_(e)) throw e;
    console.warn(JSON.stringify({ backupSweep: "token cache skipped", error: message_(e) }));
  }
}

function runSweep_(cfg, now) {
  var token = accessToken_(cfg);
  var steps = LiquidLyf.sweepSteps({
    now: now,
    dueBefore: new Date(now.getTime() - OVERDUE_MINUTES * 60000),
    minutes: ESCALATION_MINUTES,
    cap: DAILY_ALERT_CAP,
    names: LiquidLyf.docNames(cfg.projectId),
  });
  // The same loop as the Worker's drive(), but synchronous: UrlFetchApp blocks.
  var step = steps.next();
  while (!step.done) {
    var result;
    var failed = false;
    var error;
    try {
      result = perform_(cfg, token, step.value);
    } catch (e) {
      failed = true;
      error = e;
    }
    step = failed ? steps.throw(error) : steps.next(result);
  }
  return step.value;
}

function config_(props) {
  var projectId = props.FIREBASE_PROJECT_ID || PROJECT_ID;
  // Tests only: the Firestore emulator. Refused for real projects, like the Worker's emulator mode.
  var emulator = props.FIRESTORE_EMULATOR_HOST || "";
  if (emulator && projectId.indexOf("demo-") !== 0) {
    throw new Error("FIRESTORE_EMULATOR_HOST is set for a non-demo project");
  }
  var sa = null;
  if (!emulator) {
    var json = props.GCP_SA_JSON;
    if (!json) throw new Error("Script property GCP_SA_JSON is missing (see backend/apps-script/README.md)");
    sa = JSON.parse(json);
    if (sa.project_id !== projectId) {
      throw new Error("GCP_SA_JSON is a key for project " + sa.project_id + ", not " + projectId);
    }
  }
  return { projectId: projectId, emulator: emulator, sa: sa };
}

/** An OAuth token for Firestore + FCM, minted from the key and cached for ~50 minutes. */
function accessToken_(cfg) {
  if (cfg.emulator) return "owner"; // the emulator's admin token
  var cached = cacheGet_(TOKEN_CACHE_KEY);
  if (cached) return cached;

  var nowSec = Math.floor(Date.now() / 1000);
  var input = b64url_(JSON.stringify({ alg: "RS256", typ: "JWT" })) + "." +
    b64url_(JSON.stringify(LiquidLyf.jwtClaims(cfg.sa.client_email, nowSec)));
  var assertion = input + "." + b64url_(Utilities.computeRsaSha256Signature(input, cfg.sa.private_key));
  var res = fetch_(LiquidLyf.TOKEN_URL, {
    method: "post",
    contentType: "application/x-www-form-urlencoded",
    payload: "grant_type=" + encodeURIComponent(LiquidLyf.JWT_GRANT) + "&assertion=" + assertion,
    muteHttpExceptions: true,
  });
  // The body may echo details: don't log it.
  if (res.getResponseCode() !== 200) throw httpError_("token endpoint", res.getResponseCode());
  var body = JSON.parse(res.getContentText());
  cachePut_(TOKEN_CACHE_KEY, body.access_token, Math.max(60, Math.min(Number(body.expires_in) - 600, 3000)));
  return body.access_token;
}

/** Utilities' web-safe base64 keeps the "=" padding; JWTs drop it. */
function b64url_(data) {
  return Utilities.base64EncodeWebSafe(data).replace(/=+$/, "");
}

/** Performs one step of LiquidLyf.sweepSteps and returns what the step expects. */
function perform_(cfg, token, step) {
  var host = cfg.emulator ? "http://" + cfg.emulator : "https://firestore.googleapis.com";
  var base = host + "/v1/" + LiquidLyf.docNames(cfg.projectId).root;
  switch (step.op) {
    case "query":
      return LiquidLyf.parseQueryRows(post_(base + ":runQuery", LiquidLyf.queryBody(step.query), token));
    case "count":
      return LiquidLyf.parseCount(post_(base + ":runAggregationQuery", LiquidLyf.countBody(step.query, step.upTo), token));
    case "batchWrite":
      return LiquidLyf.parseBatchWrite(post_(base + ":batchWrite", { writes: step.writes }, token), step.writes.length);
    case "send":
      return send_(cfg, token, step);
  }
  throw new Error("unknown step " + step.op);
}

function post_(url, body, token) {
  var res = fetch_(url, {
    method: "post",
    contentType: "application/json",
    payload: JSON.stringify(body),
    headers: { Authorization: "Bearer " + token },
    muteHttpExceptions: true,
  });
  var code = res.getResponseCode();
  if (code < 200 || code >= 300) {
    var status = "";
    try { status = JSON.parse(res.getContentText()).error.status || ""; } catch (e) { /* not JSON */ }
    throw httpError_("Firestore", code, status);
  }
  return JSON.parse(res.getContentText());
}

function send_(cfg, token, step) {
  var msg = { condition: step.condition, data: step.data, collapseKey: step.collapseKey };
  if (cfg.emulator) {
    console.log(LiquidLyf.fcmDryRun(msg)); // there is no FCM emulator
    return "ok";
  }
  var res = fetch_(LiquidLyf.fcmUrl(cfg.projectId), {
    method: "post",
    contentType: "application/json",
    payload: JSON.stringify(LiquidLyf.fcmRequestBody(msg)),
    headers: { Authorization: "Bearer " + token },
    muteHttpExceptions: true,
  });
  var outcome = LiquidLyf.fcmOutcome(res.getResponseCode());
  if (outcome === "fatal") {
    console.error(JSON.stringify({ fcmError: res.getResponseCode(), body: res.getContentText().slice(0, 300) }));
  }
  return outcome;
}
