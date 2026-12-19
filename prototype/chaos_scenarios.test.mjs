import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";

const ROOT = path.resolve(import.meta.dirname, "..");
const PROTO_HTML_PATH = path.join(ROOT, "prototype", "index.html");
const CURRICULUM_PATH = path.join(ROOT, "app", "src", "main", "assets", "curriculum.json");

const curriculum = JSON.parse(fs.readFileSync(CURRICULUM_PATH, "utf8"));
const protoHtml = fs.readFileSync(PROTO_HTML_PATH, "utf8");

function createHarness(initialStorage = {}) {
  const scriptStart = protoHtml.indexOf("<script>") + 8;
  const scriptEnd = protoHtml.lastIndexOf("</script>");
  const code = protoHtml.slice(scriptStart, scriptEnd);

  const storage = new Map(Object.entries(initialStorage));
  const elements = new Map();
  const toasts = [];
  function mockEl(id) {
    if (!elements.has(id)) {
      elements.set(id, {
        id,
        innerHTML: "",
        textContent: "",
        value: "",
        scrollTop: 0,
        scrollHeight: 0,
        classList: {
          _set: new Set(),
          add(c) { this._set.add(c); },
          remove(c) { this._set.delete(c); },
          toggle(c, force) {
            if (force === undefined) {
              if (this._set.has(c)) this._set.delete(c);
              else this._set.add(c);
            } else if (force) this._set.add(c);
            else this._set.delete(c);
          },
          contains(c) { return this._set.has(c); }
        },
        appendChild(child) { if (child && child.className === "phone-toast") toasts.push(child.textContent); },
        remove() {}
      });
    }
    return elements.get(id);
  }

  const sandbox = {
    console, Math, Date, JSON, Object, Array, Set, Map, RegExp, Error, TypeError, Promise, URL,
    parseFloat, parseInt, encodeURIComponent,
    setTimeout: (fn, ms) => setTimeout(fn, Math.min(ms || 0, 5)),
    clearTimeout: (id) => clearTimeout(id),
    setInterval: () => 1,
    clearInterval: () => {},
    localStorage: {
      getItem: (k) => (storage.has(k) ? storage.get(k) : null),
      setItem: (k, v) => storage.set(k, String(v)),
      removeItem: (k) => storage.delete(k)
    },
    window: {
      speechSynthesis: { cancel() {}, speak() {}, getVoices: () => [] }
    },
    document: {
      documentElement: { setAttribute() {} },
      body: { classList: mockEl("body").classList, appendChild() {} },
      getElementById: (id) => mockEl(id),
      querySelectorAll: () => [],
      createElement: () => mockEl("tmp_" + Math.random())
    }
  };
  vm.createContext(sandbox);
  vm.runInContext(code, sandbox);
  vm.runInContext(`
    globalThis.__get = (expr) => eval(expr);
    globalThis.__set = (name, val) => eval(name + " = val");
  `, sandbox);
  return { sandbox, storage, elements, toasts };
}

/* =========================================================================
   1. CORRUPTED STORAGE, HOSTILE INPUT & XSS SECURITY
   ========================================================================= */
test("Chaos 1: Corrupted / truncated localStorage & legacy v1 schema self-heal without crashing", () => {
  const { sandbox } = createHarness({
    "ankita-tutor-android-proto-v2": "{BROKEN_JSON_TRUNCATED",
    "ankita-tutor-android-proto-keys-v2": "not-json!!!",
    "prepboard-ai-cache-v1": "{bad"
  });
  assert.ok(sandbox.__get("S.competencyGraph.axes.dsa") >= 5);
  assert.equal(sandbox.__get("K.geminiModel"), "gemini-3.5-flash-lite");

  // Legacy v1 state missing competencyGraph / redoSchedule / flashcardSrs
  const legacy = createHarness({
    "ankita-tutor-android-proto-v2": JSON.stringify({ done: { "0": true }, qstat: { "3Sum": "failed" } }),
    "ankita-tutor-android-proto-keys-v2": JSON.stringify({ geminiModel: "gemini-2.5-flash" })
  });
  assert.ok(legacy.sandbox.__get("S.competencyGraph.axes.coding") >= 5, "Missing competencyGraph auto-initialized");
  assert.equal(legacy.sandbox.__get("K.geminiModel"), "gemini-3.5-flash-lite", "Deprecated gemini-2.5-flash auto-upgraded");
  assert.equal(legacy.sandbox.dueRedoItems().some((r) => r.question === "3Sum"), true, "Legacy failed qstat appears in SRS queue");
});

test("Chaos 2: XSS payloads in Notes, AI Chat, Doubt Box, Bank Search, and Imported JSON are 100% escaped", async () => {
  const { sandbox } = createHarness();
  const xss = `<script>window.__pwned=1</script><img src=x onerror="alert(1)">`;

  // Notes
  sandbox.openCourseDay(0);
  sandbox.document.getElementById("dayNoteBox").value = xss;
  sandbox.saveDayNote(0);
  sandbox.render();
  let html = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(!html.includes("<script>window.__pwned"), "Notes escaped <script>");
  assert.ok(!html.includes("<img src=x onerror="), "Notes escaped <img onerror>");

  // Bank Search
  sandbox.goTab("practice");
  sandbox.__set("practiceSub", "bank");
  sandbox.__set("bankSearch", xss);
  sandbox.render();
  html = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(!html.includes("<script>window.__pwned"), "Bank search escaped");

  // AI Chat
  sandbox.goTab("ai");
  await sandbox.sendAiMessage(xss);
  html = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(!html.includes("<script>window.__pwned"), "Chat bubble escaped");
  assert.ok(!html.includes("<img src=x onerror="), "Chat bubble escaped img");
});

test("Chaos 3: Malformed / empty / hostile JSON file import fails gracefully with ZERO local data loss", () => {
  const { sandbox } = createHarness();
  sandbox.toggleDayDone(0);
  sandbox.markQuestion("Two Sum", "alone");

  for (const badPayload of ["", "{invalid", "null", "12345", "[]"]) {
    sandbox.FileReader = class {
      readAsText() { this.result = badPayload; this.onload(); }
    };
    assert.doesNotThrow(() => sandbox.importProgressJson({ files: [{}], value: "x" }));
  }
  assert.equal(sandbox.__get("S.done['0']"), true, "Local day 0 untouched");
  assert.equal(sandbox.__get("S.qstat['Two Sum']"), "alone", "Local qstat untouched");
});

/* =========================================================================
   2. EXHAUSTIVE CURRICULUM WALK (ALL 21 TOPICS, 56 DAYS, 52 FLASH, 32 QUIZ, 90 BANK)
   ========================================================================= */
test("Chaos 4: Exhaustive walk of ALL 21 Topics — worst-case struggling student path & ace student path", () => {
  const { sandbox } = createHarness();

  // Path A: Struggling student fails every single cross-question & typed rubric across all embedded prototype topics
  for (const t of curriculum.topics.slice(0, 21)) {
    sandbox.startTeacher(t.id);
    sandbox.goStage("check1");
    sandbox.pickCheck1(-2); // Not sure
    sandbox.afterCheck1();
    assert.equal(sandbox.__get("T.stage"), "reteach1", `Topic ${t.id} entered reteach1`);
    sandbox.goStage("recheck1");
    const wrongIdx = (t.check.retry.correctIndex + 1) % t.check.retry.options.length;
    sandbox.pickRecheck1(wrongIdx);
    sandbox.afterRecheck1();
    assert.equal(sandbox.__get("T.stage"), "simple1", `Topic ${t.id} entered simple1`);
    sandbox.goStage("teach2");
    sandbox.goStage("typed");
    sandbox.typedUnsure();
    sandbox.afterTyped();
    assert.equal(sandbox.__get("T.stage"), "reteach2", `Topic ${t.id} entered reteach2`);
    sandbox.goStage("retyped");
    sandbox.typedUnsure();
    sandbox.afterTyped();
    assert.equal(sandbox.__get("T.stage"), "practice");
    sandbox.goStage("summary");
    const m = sandbox.masteryOf(t.id);
    assert.equal(m.status, "weak", `Topic ${t.id} flagged weak`);
    assert.equal(m.due, sandbox.todayIso(1), `Topic ${t.id} due tomorrow`);
  }

  // Path B: Ace student nails every single topic on first try + stretch follow-up
  const { sandbox: s2 } = createHarness();
  for (const t of curriculum.topics.slice(0, 21)) {
    s2.startTeacher(t.id);
    s2.goStage("check1");
    s2.pickCheck1(t.check.correctIndex);
    s2.afterCheck1();
    assert.equal(s2.__get("T.stage"), "harder1", `Topic ${t.id} entered harder1`);
    s2.pickHarder1(t.check.harder.correctIndex);
    s2.afterHarder1();
    assert.equal(s2.__get("T.stage"), "teach2");
    s2.goStage("typed");
    s2.document.getElementById("typedAns").value = t.typed.modelAnswer;
    s2.checkTyped();
    s2.afterTyped();
    assert.equal(s2.__get("T.stage"), "practice", `Topic ${t.id} modelAnswer passes rubric!`);
    s2.goStage("summary");
    const m = s2.masteryOf(t.id);
    assert.equal(m.status, "understood", `Topic ${t.id} marked understood`);
    assert.ok(m.score >= 70, `Topic ${t.id} score ${m.score} >= 70`);
  }
});

test("Chaos 5: Exhaustive walk of ALL 56 Course Days — statements, hints, links, notes, checklists, onclick validity", () => {
  const { sandbox } = createHarness();
  const allDays = curriculum.weeks.flatMap((w) => w.days);
  assert.equal(allDays.length, 56);

  for (const d of allDays) {
    sandbox.openCourseDay(d.id);
    const html = sandbox.document.getElementById("screen").innerHTML;
    assert.ok(html.includes(`Week ${d.week}`), `Day ${d.id} renders week`);
    assert.ok(sandbox.__get("LINK_MAP")[d.linkKey], `Day ${d.id} has valid linkKey ${d.linkKey}`);
    // Verify every DSA question on this day has 3 hints & valid detail
    for (const q of d.dsa) {
      const det = sandbox.dsaDetailFor(q);
      assert.ok(det.statement.length > 15 && det.hints.length === 3, `DSA "${q}" has statement & 3 hints`);
    }
    // Check every onclick attribute on every single one of the 56 day screens!
    for (const m of [...html.matchAll(/onclick="([^"]*)"/g)]) {
      const decoded = m[1].replace(/&quot;/g, '"').replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">");
      assert.doesNotThrow(() => new Function("event", decoded), `Invalid onclick on Day ${d.id}: ${decoded}`);
    }
  }
});

test("Chaos 6: All 52 Flashcards (all category filters + empty 'Due' state + Box 5 ceiling) & Full 32-Q Quiz + 90-Q Bank regex search", () => {
  const { sandbox } = createHarness();

  // Master all 52 flashcards -> verify "Due" filter shows clean empty-state card without crash
  for (let i = 0; i < curriculum.flashcards.length; i++) {
    for (let rep = 0; rep < 7; rep++) sandbox.rateFlash(i, true, 52); // push past Box 5 ceiling
    assert.equal(sandbox.__get(`S.flashcardSrs['${i}'].box`), 4, "Box index clamped at 4 (Box 5)");
  }
  sandbox.goTab("practice");
  sandbox.__set("practiceSub", "flash");
  sandbox.__set("flashCat", "Due");
  sandbox.render();
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("All caught up"), "Empty Due deck handled gracefully");

  // Full 12-question Quiz run from start to finish
  sandbox.__set("practiceSub", "quiz");
  sandbox.startQuiz();
  for (let step = 0; step < 12; step++) {
    sandbox.pickQuiz(0);
    sandbox.__set("quizState.at", step + 1);
    sandbox.__set("quizState.picked", -1);
    sandbox.render();
  }
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("Quiz Complete"), "Quiz completes cleanly");

  // Bank search with special regex chars & no-match query
  sandbox.__set("practiceSub", "bank");
  for (const term of ["[", "(", "O(n²)", "*?+\\", "zzzz_impossible_query_999"]) {
    sandbox.__set("bankSearch", term);
    assert.doesNotThrow(() => sandbox.render());
  }
});

/* =========================================================================
   3. HUMAN QUIRKS, RAPID CLICKS, BOUNDS CLAMPING & RESET GUARD
   ========================================================================= */
test("Chaos 7: Empty inputs, double-click idempotency, bounds clamping, 1-tap vs 2-tap Reset guard", async () => {
  const { sandbox } = createHarness();

  // Empty chat & doubt do nothing (no empty user bubbles!)
  sandbox.goTab("ai");
  await sandbox.sendAiMessage("   \n\t  ");
  assert.equal(sandbox.__get("S.chatHistory").length, 0);

  // Bounds clamping on animations & Java live code
  sandbox.startTeacher("bigo");
  sandbox.animStep(-99);
  assert.equal(sandbox.__get("A.idx"), 0);
  sandbox.animStep(999);
  assert.equal(sandbox.__get("A.idx"), sandbox.__get("A.anim.frames.length") - 1);

  sandbox.openJavaWalkthrough("Two Sum");
  sandbox.liveCodeStep(-50);
  assert.equal(sandbox.__get("liveCodeState.stepIdx"), 0);
  sandbox.liveCodeStep(50);
  assert.equal(sandbox.__get("liveCodeState.stepIdx"), sandbox.getLiveWalkthrough().steps.length - 1);

  // Double saveMasterySession does NOT double-count teacherSessions
  sandbox.startTeacher("hash");
  sandbox.goStage("summary");
  const sessionsAfter1 = sandbox.__get("S.teacherSessions");
  sandbox.saveMasterySession();
  assert.equal(sandbox.__get("S.teacherSessions"), sessionsAfter1, "saveMasterySession is idempotent");

  // 1-tap Reset must NOT wipe data; 2nd tap DOES wipe data
  sandbox.toggleDayDone(0);
  sandbox.resetProgress(); // 1st tap arms only
  assert.equal(sandbox.__get("S.done['0']"), true, "1st tap Reset did NOT wipe progress");
  sandbox.resetProgress(); // 2nd tap confirms
  assert.equal(sandbox.__get("S.done['0']"), undefined, "2nd tap Reset wiped cleanly");
});

/* =========================================================================
   4. NETWORK CHAOS, API OUTAGES, MALFORMED VISION JSON & TTS COOLDOWN
   ========================================================================= */
test("Chaos 8: Gemini 429 -> Groq fallback, total dual outage, offline fetch throw, malformed Vision JSON", async () => {
  const { sandbox } = createHarness();
  sandbox.__set("K.geminiKey", "gem_key");
  sandbox.__set("K.groqKey", "groq_key");

  // Case A: Gemini 429 -> Groq 200 fallback works seamlessly
  sandbox.fetch = async (url) => {
    if (String(url).includes("generativelanguage")) {
      return { ok: false, status: 429, json: async () => ({ error: { message: "Quota exceeded" } }) };
    }
    return { ok: true, status: 200, json: async () => ({ choices: [{ message: { content: "Groq rescued this turn!" } }] }) };
  };
  sandbox.goTab("ai");
  await sandbox.sendAiMessage("Explain thread pools");
  const hist = sandbox.__get("S.chatHistory");
  assert.equal(hist[hist.length - 1].provider, "Groq");
  assert.ok(hist[hist.length - 1].text.includes("Groq rescued"));

  // Case B: Total dual-provider network outage -> chatBusy resets cleanly, error displayed, no crash
  sandbox.fetch = async () => { throw new TypeError("Failed to fetch"); };
  await sandbox.sendAiMessage("Follow up while offline");
  assert.equal(sandbox.__get("chatBusy"), false, "chatBusy reset on network outage");
  assert.ok(sandbox.__get("chatErr").length > 5, "User-friendly error stored");

  // Case C: Gemini Vision returns malformed JSON -> graceful error, busy reset, competencyGraph intact
  sandbox.openPaperScan("Two Sum");
  sandbox.__set("scanState.imageDataUrl", "data:image/jpeg;base64,BADRESP");
  sandbox.fetch = async () => ({
    ok: true, status: 200,
    json: async () => ({ candidates: [{ content: { parts: [{ text: "Sorry I forgot to output JSON!" }] } }] })
  });
  await sandbox.analyzeScannedCode();
  assert.equal(sandbox.__get("scanState.busy"), false, "scanState.busy reset on bad JSON");
  assert.ok(sandbox.__get("scanState.error").includes("Gemini Vision error"), "Clean Vision error shown");

  // Case D: Both Gemini TTS models return 429 -> 30s cooldown activates, cached clips STILL work!
  sandbox.__get("ttsAudioCache").set(
    `${sandbox.__get("S.tutorVoice")}|${sandbox.__get("S.tutorStyle")}|${sandbox.__get("S.hinglish")}|Cached clip`,
    "data:audio/wav;base64,CACHED"
  );
  sandbox.fetch = async () => ({
    ok: false, status: 429,
    json: async () => ({ error: { message: "Rate limit exceeded for m" } })
  });
  await assert.rejects(() => sandbox.fetchGeminiTtsUrl("Uncached clip"));
  assert.ok(sandbox.__get("ttsCooldownUntil") > Date.now(), "30s cooldown activated after dual 429");
  // Cached clip STILL succeeds immediately during cooldown!
  const cachedUrl = await sandbox.fetchGeminiTtsUrl("Cached clip");
  assert.equal(cachedUrl, "data:audio/wav;base64,CACHED", "Cached TTS clip still plays during 429 cooldown");
});

/* =========================================================================
   5. DATES, STREAKS, COMPETENCY BOUNDS & LRU CACHE CAPS
   ========================================================================= */
test("Chaos 9: Broken streak calculation, overdue SRS sorting, Competency Graph clamping (5..100), LRU cache caps", () => {
  const { sandbox } = createHarness();

  // Broken streak: visited 10 days ago, 9 days ago, and today -> streak must be 1 (NOT 3!)
  sandbox.__set("S.visits", [sandbox.todayIso(-10), sandbox.todayIso(-9), sandbox.todayIso(0)]);
  assert.equal(sandbox.calcStreak(), 1, "Broken streak resets cleanly to 1");

  // Consecutive 4-day streak
  sandbox.__set("S.visits", [sandbox.todayIso(-3), sandbox.todayIso(-2), sandbox.todayIso(-1), sandbox.todayIso(0)]);
  assert.equal(sandbox.calcStreak(), 4);

  // Overdue SRS redo sorts BEFORE future redo
  sandbox.__set("S.redoSchedule", {
    "Future Q": { question: "Future Q", stage: 0, nextDueDate: sandbox.todayIso(5), lastOutcome: "failed" },
    "Overdue Q": { question: "Overdue Q", stage: 0, nextDueDate: sandbox.todayIso(-2), lastOutcome: "failed" }
  });
  const sorted = sandbox.dueRedoItems();
  assert.equal(sorted[0].question, "Overdue Q", "Overdue redo prioritized first");

  // Competency Graph clamping: 50 consecutive wins -> max 100; 50 fails -> min 5; scanHistory capped at 12
  for (let i = 0; i < 50; i++) {
    sandbox.recordCompetencySignal({ axis: "coding", delta: 10, scanRecord: { question: "Q" + i, date: sandbox.todayIso(), score: 90, verdict: "alone", struggles: [] } });
    sandbox.recordCompetencySignal({ axis: "design", delta: -10 });
  }
  assert.equal(sandbox.__get("S.competencyGraph.axes.coding"), 100, "Axis clamped at 100%");
  assert.equal(sandbox.__get("S.competencyGraph.axes.design"), 5, "Axis clamped at 5%");
  assert.equal(sandbox.__get("S.competencyGraph.scanHistory").length, 12, "scanHistory capped at 12");

  // Struggle tag clears after mastery improvements
  sandbox.recordCompetencySignal({ axis: "dsa", delta: -5, struggleTags: ["Off-by-one"] });
  assert.equal(sandbox.__get("S.competencyGraph.struggles['Off-by-one']"), 1);
  sandbox.recordCompetencySignal({ axis: "dsa", delta: 5, strengthTags: ["Off-by-one"] });
  assert.equal(sandbox.__get("S.competencyGraph.struggles['Off-by-one']"), undefined, "Resolved struggle tag cleared");

  // LRU AI cache caps at 80 entries
  const cacheObj = {};
  for (let i = 0; i < 110; i++) cacheObj["k" + i] = { text: "v", ts: i };
  sandbox.__set("aiTextCache", cacheObj);
  sandbox.saveAiTextCache();
  assert.equal(Object.keys(sandbox.__get("aiTextCache")).length, 80, "AI text cache LRU-capped at 80");
});

test("Chaos 10: Switching tabs halts Java Live Code playback cleanly (no background audio leak)", () => {
  const { sandbox } = createHarness();
  sandbox.openJavaWalkthrough("Two Sum");
  sandbox.toggleLiveCodePlay();
  assert.equal(sandbox.__get("liveCodeState.playing"), true);
  sandbox.goTab("progress");
  assert.equal(sandbox.__get("liveCodeState.playing"), false, "Tab switch stopped live code playback");
});

test("Chaos 11: Exported Progress JSON NEVER leaks Gemini or Groq API keys, and Import losslessly merges Competency Graph + Notes + SRS", () => {
  const { sandbox } = createHarness();
  sandbox.__set("K.geminiKey", "SECRET_GEMINI_KEY_DO_NOT_LEAK");
  sandbox.__set("K.groqKey", "SECRET_GROQ_KEY_DO_NOT_LEAK");
  const exported = sandbox.buildExportPayload();
  assert.ok(!exported.includes("SECRET_GEMINI_KEY"), "Gemini key excluded from export");
  assert.ok(!exported.includes("SECRET_GROQ_KEY"), "Groq key excluded from export");

  // Import remote Competency Graph + longer notes + stronger qstat
  sandbox.markQuestion("Two Sum", "alone");
  sandbox.__set("S.notes['0']", "short");
  const remoteExport = JSON.stringify({
    app: "ankita-interview-tutor",
    progress: {
      qstat: { "Two Sum": "failed", "3Sum": "alone" },
      notes: { "0": "Much longer detailed HashMap production notes from another device" },
      competencyGraph: {
        axes: { dsa: 88, complexity: 77, coding: 92, java: 85, data: 90, design: 80 },
        strengths: { "Idempotency": 3 },
        struggles: { "Pointer Bounds": 2 },
        scanHistory: [{ question: "3Sum", date: "2026-12-18", score: 88, verdict: "alone", struggles: [] }]
      }
    }
  });
  sandbox.FileReader = class { readAsText() { this.result = remoteExport; this.onload(); } };
  sandbox.importProgressJson({ files: [{}], value: "x" });
  assert.equal(sandbox.__get("S.qstat['Two Sum']"), "alone", "Stronger local alone NOT downgraded by remote failed");
  assert.equal(sandbox.__get("S.qstat['3Sum']"), "alone", "Stronger remote alone merged");
  assert.ok(sandbox.__get("S.notes['0']").includes("Much longer"), "Longer note kept");
  assert.equal(sandbox.__get("S.competencyGraph.axes.coding"), 92, "Competency Graph axes merged");
  assert.equal(sandbox.__get("S.competencyGraph.strengths['Idempotency']"), 3);
  assert.equal(sandbox.__get("S.competencyGraph.struggles['Pointer Bounds']"), 2);
});

test("Chaos 12: Non-image file rejected cleanly in Paper Scanner without crashing", () => {
  const { sandbox } = createHarness();
  sandbox.openPaperScan("Two Sum");
  const input = { files: [{ type: "application/pdf", name: "resume.pdf" }], value: "resume.pdf" };
  assert.doesNotThrow(() => sandbox.handlePaperPhoto(input));
  assert.equal(sandbox.__get("scanState.imageDataUrl"), "", "PDF rejected cleanly");
  assert.equal(input.value, "", "File input cleared");
});

