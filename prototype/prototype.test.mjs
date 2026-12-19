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

function loadPrototypeHarness() {
  const scriptStart = protoHtml.indexOf("<script>") + 8;
  const scriptEnd = protoHtml.lastIndexOf("</script>");
  const code = protoHtml.slice(scriptStart, scriptEnd);

  const storage = new Map();
  const elements = new Map();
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
        appendChild() {},
        remove() {}
      });
    }
    return elements.get(id);
  }

  const sandbox = {
    console,
    Math,
    Date,
    JSON,
    Object,
    Array,
    Set,
    Map,
    RegExp,
    Error,
    Promise,
    parseFloat,
    parseInt,
    encodeURIComponent,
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
      speechSynthesis: { cancel() {}, speak() {} }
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
  // Expose lexical bindings (let/const) via helper getter/setter inside sandbox
  vm.runInContext(`
    globalThis.__get = (expr) => eval(expr);
    globalThis.__set = (name, val) => eval(name + " = val");
  `, sandbox);
  return { sandbox, storage, elements };
}

test("Curriculum JSON integrity: 56 days, 25 topics (15 DSA w/ Time+Space), 50 animations, 52 flashcards, 32 quiz, 90 bank", () => {
  assert.equal(curriculum.weeks.length, 8);
  const allDays = curriculum.weeks.flatMap((w) => w.days);
  assert.equal(allDays.length, 56);
  assert.equal(curriculum.topics.length, 25);
  assert.equal(curriculum.topics[0].id, "bigo", "Big-O Time & Space Complexity is Topic #1");
  assert.equal(curriculum.topics.filter((t) => t.complexity && t.complexity.time && t.complexity.space).length, 15, "All 15 DSA topics have explicit Time & Space complexity");
  const devRe = /[\u0900-\u097F]/;
  for (const t of curriculum.topics) {
    assert.ok(!devRe.test(t.title) && !devRe.test(t.useCaseEn || "") && !devRe.test(t.step1.body), `Topic ${t.id} visible text is 100% English`);
    for (const fr of [...t.animation.frames, ...t.check.altAnimation.frames]) {
      assert.ok(!devRe.test(fr.caption) && !devRe.test(fr.note || ""), `Frame in ${t.id} visible caption is 100% English`);
    }
  }
  assert.equal(curriculum.flashcards.length, 52);
  assert.equal(curriculum.quiz.length, 32);
  assert.equal(curriculum.diagnostic.length, 8);
  assert.equal(curriculum.bigOCheatSheet.length, 6);

  const bankCount = curriculum.questionBank.reduce((sum, c) => sum + c.questions.length, 0);
  assert.equal(bankCount, 90);

  // Verify every quiz question has valid correctIndex
  for (const q of curriculum.quiz) {
    assert.ok(q.options.length >= 2, `Quiz ${q.id} options`);
    assert.ok(q.correctIndex >= 0 && q.correctIndex < q.options.length, `Quiz ${q.id} correctIndex`);
  }

  // Verify every topic has valid primary + alternate animation frames, MCQ bounds, and rubric
  for (const t of curriculum.topics) {
    assert.ok(t.animation.frames.length >= 2, `Topic ${t.id} primary anim`);
    assert.ok(t.check.altAnimation.frames.length >= 2, `Topic ${t.id} alt anim`);
    assert.ok(t.check.correctIndex >= 0 && t.check.correctIndex < t.check.options.length);
    assert.ok(t.check.retry.correctIndex >= 0 && t.check.retry.correctIndex < t.check.retry.options.length);
    assert.ok(t.check.harder.correctIndex >= 0 && t.check.harder.correctIndex < t.check.harder.options.length);
    assert.ok(t.typed.rubric.length >= 3, `Topic ${t.id} rubric`);
    for (const anim of [t.animation, t.check.altAnimation]) {
      for (const f of anim.frames) {
        assert.ok(f.items.length > 0, `Topic ${t.id} frame has items`);
        for (const hi of f.highlighted) assert.ok(hi >= 0 && hi < f.items.length);
        for (const dn of f.done) assert.ok(dn >= 0 && dn < f.items.length);
      }
    }
  }
});

test("Prototype renders all 4 unified tabs, Learn sub-tabs, and Practice sub-tabs without throwing", () => {
  const { sandbox } = loadPrototypeHarness();
  for (const tab of ["learn", "practice", "ai", "progress"]) {
    sandbox.goTab(tab);
    const html = sandbox.document.getElementById("screen").innerHTML;
    assert.ok(html.length > 100, `Tab ${tab} rendered non-empty content`);
  }
  sandbox.goTab("learn");
  for (const sub of ["topics", "plan", "animations"]) {
    sandbox.__set("learnSub", sub);
    sandbox.render();
    const html = sandbox.document.getElementById("screen").innerHTML;
    assert.ok(html.length > 100, `Learn subtab ${sub} rendered non-empty content`);
  }
  sandbox.goTab("practice");
  for (const sub of ["scan", "voice", "flash", "quiz", "bank", "playbooks"]) {
    sandbox.__set("practiceSub", sub);
    sandbox.render();
    const html = sandbox.document.getElementById("screen").innerHTML;
    assert.ok(html.length > 100, `Practice subtab ${sub} rendered non-empty content`);
  }
});

test("Adaptive Teacher loop: wrong answer triggers alternate example, then re-confirm -> mastery saved", () => {
  const { sandbox } = loadPrototypeHarness();
  // Verify Time & Space Complexity strip renders on DSA topics
  sandbox.startTeacher("bigo");
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("⏱️ Time:") && sandbox.document.getElementById("screen").innerHTML.includes("💾 Space:"), "Time & Space Complexity strip renders on DSA topics");

  sandbox.startTeacher("payments");
  assert.equal(sandbox.__get("T.stage"), "teach1");

  // Move to cross-question and pick "Not sure" (-2)
  sandbox.goStage("check1");
  sandbox.pickCheck1(-2);
  sandbox.afterCheck1();
  assert.equal(sandbox.__get("T.stage"), "reteach1", "Wrong/unsure must route to alternate example reteach1");

  // Move to fresh re-confirm and answer correctly
  sandbox.goStage("recheck1");
  const retryCorrect = sandbox.__get("T.topic.check.retry.correctIndex");
  sandbox.pickRecheck1(retryCorrect);
  assert.equal(sandbox.__get("T.check1"), "reteach");
  sandbox.afterRecheck1();
  assert.equal(sandbox.__get("T.stage"), "teach2");

  // Typed explanation passes rubric
  sandbox.goStage("typed");
  const modelAns = sandbox.__get("T.topic.typed.modelAnswer");
  sandbox.document.getElementById("typedAns").value = modelAns;
  sandbox.checkTyped();
  sandbox.afterTyped();
  assert.equal(sandbox.__get("T.typed1"), "first");
  assert.equal(sandbox.__get("T.stage"), "practice");

  // Summary saves mastery (22 + 35 = 57 -> learning, due +3d)
  sandbox.goStage("summary");
  const mastery = sandbox.masteryOf("payments");
  assert.equal(mastery.score, 57);
  assert.equal(mastery.status, "learning");
  assert.equal(mastery.due, sandbox.todayIso(3));
});

test("Spaced Repetition DSA Redo Queue progresses +3d -> +7d -> +21d -> graduated", () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.markQuestion("3Sum", "failed");
  let sched = sandbox.__get("S.redoSchedule['3Sum']");
  assert.equal(sched.stage, 0);
  assert.equal(sched.nextDueDate, sandbox.todayIso(3));

  // Solve alone on review #1 -> advances to stage 1 (+7d)
  sandbox.markQuestion("3Sum", "alone");
  sched = sandbox.__get("S.redoSchedule['3Sum']");
  assert.equal(sched.stage, 1);
  assert.equal(sched.nextDueDate, sandbox.todayIso(7));

  // Solve alone on review #2 -> advances to stage 2 (+21d)
  sandbox.markQuestion("3Sum", "alone");
  sched = sandbox.__get("S.redoSchedule['3Sum']");
  assert.equal(sched.stage, 2);
  assert.equal(sched.nextDueDate, sandbox.todayIso(21));

  // Solve alone on review #3 -> graduates (no longer due)
  sandbox.markQuestion("3Sum", "alone");
  sched = sandbox.__get("S.redoSchedule['3Sum']");
  assert.equal(sched.stage, 3);
  assert.equal(sched.nextDueDate, "");
  assert.equal(sandbox.dueRedoItems().some((r) => r.question === "3Sum"), false);
});

test("Leitner Flashcards promote boxes (+1d, +3d, +7d, +14d, +30d) and reset on Still learning", () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.rateFlash(0, true, 40);
  assert.equal(sandbox.__get("S.flashcardSrs['0'].box"), 0);
  assert.equal(sandbox.__get("S.flashcardSrs['0'].nextDueDate"), sandbox.todayIso(1));

  sandbox.rateFlash(0, true, 40);
  assert.equal(sandbox.__get("S.flashcardSrs['0'].box"), 1);
  assert.equal(sandbox.__get("S.flashcardSrs['0'].nextDueDate"), sandbox.todayIso(3));

  sandbox.rateFlash(0, false, 40);
  assert.equal(sandbox.__get("S.flashcardSrs['0'].box"), 0);
  assert.equal(sandbox.__get("S.known['0']"), undefined);
});

test("Interview Timers compute exact phase boundaries for all 5 presets", () => {
  const { sandbox } = loadPrototypeHarness();
  const presets = sandbox.__get("TIMER_PRESETS");
  assert.equal(presets.length, 5);

  const pitch = sandbox.getPreset("pitch_90");
  assert.equal(sandbox.activePhase(pitch, 0).total, 90);
  assert.equal(sandbox.activePhase(pitch, 0).phase.name, "Role & Stack");
  assert.equal(sandbox.activePhase(pitch, 25).phase.name, "Flagship Project");
  assert.equal(sandbox.activePhase(pitch, 65).phase.name, "Result");
  assert.equal(sandbox.activePhase(pitch, 85).phase.name, "Why Here");
  assert.equal(sandbox.activePhase(pitch, 90).totalRem, 0);

  const dsa = sandbox.getPreset("dsa_25");
  assert.equal(sandbox.activePhase(dsa, 0).total, 1500);
  assert.equal(sandbox.activePhase(dsa, 125).phase.name, "2. Brute force");
  assert.equal(sandbox.activePhase(dsa, 650).phase.name, "4. Code in Java");
});

test("Pen & Paper Red-Pen Scanner: overlays corrections on uploaded photo, speaks feedback & updates Competency Graph", async () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.openPaperScan("Two Sum");
  assert.equal(sandbox.__get("curTab"), "practice");
  assert.equal(sandbox.__get("practiceSub"), "scan");

  // 1) Buggy notebook sample -> red-pen bug highlight + struggle tags auto-recorded in Competency Graph!
  sandbox.__set("scanState.imageDataUrl", "data:image/jpeg;base64,BUGGY");
  sandbox.__set("scanState.sampleKind", "buggy");
  await sandbox.analyzeScannedCode();
  let res = sandbox.__get("scanState.result");
  assert.equal(res.verdict, "hint");
  assert.ok(res.annotations.some((a) => a.type === "bug" && a.fix.length > 0), "Contains red-pen bug annotation with fix");
  assert.ok(res.spokenFeedback.length > 20, "Generates spoken Hinglish teacher feedback");
  const screenHtml = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(screenHtml.includes("Graded Notebook Photo") && screenHtml.includes("<svg"), "Draws SVG red-pen overlay directly on uploaded photo");
  assert.equal(sandbox.__get("S.competencyGraph.struggles['Self-Pair Edge Case']"), 1, "Struggle auto-stored in Competency Graph");
  assert.equal(sandbox.__get("S.competencyGraph.scanHistory").length, 1, "Scan auto-logged to history");

  // 2) Clean notebook sample -> green checkmarks + improves coding axis + AI prompt knows competency graph
  sandbox.__set("scanState.sampleKind", "clean");
  const beforeCoding = sandbox.__get("S.competencyGraph.axes.coding");
  await sandbox.analyzeScannedCode();
  res = sandbox.__get("scanState.result");
  assert.equal(res.verdict, "alone");
  assert.ok(sandbox.__get("S.competencyGraph.axes.coding") > beforeCoding, "Coding confidence increased");
  assert.ok(sandbox.buildSystemPrompt().includes("Competency Graph="), "AI Tutor prompt includes live Competency Graph");

  // 3) Progress Radar Intelligence Graph renders valid SVG with zero NaN
  sandbox.goTab("progress");
  const progHtml = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(progHtml.includes("Competency Intelligence Graph") && progHtml.includes("<polygon"), "Radar Intelligence Graph rendered");
  assert.ok(!progHtml.includes("NaN"), "Zero NaN coordinates in radar SVG");
});

test("Offline Demo AI Tutor persists chat history and replies contextually", async () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.goTab("ai");
  await sandbox.sendAiMessage("Cross-question me on idempotency & webhooks");
  const history = sandbox.__get("S.chatHistory");
  assert.equal(history.length, 2);
  assert.equal(history[0].role, "user");
  assert.equal(history[1].role, "assistant");
  assert.ok(history[1].text.toLowerCase().includes("idempotency"));
});

test("Web-compatible Progress JSON import merges without losing local data", () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.toggleDayDone(0);
  sandbox.markQuestion("Two Sum", "alone");

  const webExport = JSON.stringify({
    app: "ankita-interview-tutor",
    exportedAt: "2026-12-19T00:00:00Z",
    progress: {
      done: { "1": true },
      known: { "5": true },
      bank: { "0-0": true },
      qstat: { "3Sum": "failed" },
      quizBest: 20,
      mastery: {
        hash: { score: 88, status: "understood", attempts: 2, correct: 4, due: "2026-12-26", last: "2026-12-19" }
      }
    }
  });

  // Simulate FileReader inside sandbox
  sandbox.FileReader = class {
    readAsText() {
      this.result = webExport;
      this.onload();
    }
  };
  sandbox.importProgressJson({ files: [{}], value: "x" });
  assert.equal(sandbox.__get("S.done['0']"), true, "Local day 0 preserved");
  assert.equal(sandbox.__get("S.done['1']"), true, "Remote day 1 merged");
  assert.equal(sandbox.__get("S.quizBest"), 20);
  assert.equal(sandbox.masteryOf("hash").score, 88);
  assert.equal(sandbox.dueRedoItems().some((r) => r.question === "3Sum"), true, "Imported failed DSA enters redo queue");
});

test("YouTube Whiteboard SVG renderer generates valid SVG for all 34 animations (flow, row, tree, stack, grid, chalkboard)", () => {
  const { sandbox } = loadPrototypeHarness();
  let renderedFrames = 0;
  for (const t of curriculum.topics) {
    for (const anim of [t.animation, t.check.altAnimation]) {
      for (let i = 0; i < anim.frames.length; i++) {
        const svg = sandbox.buildWhiteboardSvg(anim, anim.frames[i], i);
        assert.ok(svg.startsWith("<svg") && svg.endsWith("</svg>"), `Valid SVG for ${t.id} frame ${i}`);
        assert.ok(!svg.includes("NaN") && !svg.includes("undefined"), `No NaN/undefined in ${t.id} frame ${i}`);
        renderedFrames++;
      }
      const widgetHtml = sandbox.animWidget(anim);
      assert.ok(widgetHtml.includes("wb-player"), "Contains whiteboard player wrapper");
      assert.ok(widgetHtml.includes("wb-scrubber"), "Contains YouTube-style scrubber");
      assert.ok(widgetHtml.includes("Narrate"), "Contains voiceover narration control");
    }
  }
  // Also test Chalkboard mode toggle
  sandbox.__set("wbChalkMode", true);
  const chalkHtml = sandbox.animWidget(curriculum.topics[0].animation);
  assert.ok(chalkHtml.includes("wb-player chalk"), "Chalkboard mode class applied");
  assert.ok(renderedFrames >= 115, `Rendered ${renderedFrames} total whiteboard frames cleanly`);
});

test("HTML Attribute Regression Guard: zero broken unescaped quotes in onclick handlers across all screens", async () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.seedDemoProgress();

  const viewsToCheck = [];
  sandbox.goTab("teacher"); viewsToCheck.push(["teacher", sandbox.document.getElementById("screen").innerHTML]);
  sandbox.startTeacher("hash"); viewsToCheck.push(["teacher-step1", sandbox.document.getElementById("screen").innerHTML]);
  sandbox.goStage("check1"); viewsToCheck.push(["teacher-check1", sandbox.document.getElementById("screen").innerHTML]);
  sandbox.openCourseDay(0); viewsToCheck.push(["course-day0", sandbox.document.getElementById("screen").innerHTML]);
  sandbox.openPaperScan("Two Sum");
  sandbox.__set("scanState.imageDataUrl", "data:image/jpeg;base64,AAAA");
  await sandbox.analyzeScannedCode();
  viewsToCheck.push(["paper-scan-result", sandbox.document.getElementById("screen").innerHTML]);
  sandbox.goTab("practice");
  for (const sub of ["voice", "flash", "quiz", "bank", "playbooks"]) {
    sandbox.__set("practiceSub", sub); sandbox.render();
    viewsToCheck.push(["practice-" + sub, sandbox.document.getElementById("screen").innerHTML]);
  }
  sandbox.goTab("ai"); viewsToCheck.push(["ai", sandbox.document.getElementById("screen").innerHTML]);
  sandbox.goTab("progress"); viewsToCheck.push(["progress", sandbox.document.getElementById("screen").innerHTML]);

  for (const [name, html] of viewsToCheck) {
    // Parse every onclick="..." attribute and verify its decoded JS is syntactically valid!
    const matches = [...html.matchAll(/onclick="([^"]*)"/g)];
    for (const m of matches) {
      const decoded = m[1].replace(/&quot;/g, '"').replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">");
      assert.doesNotThrow(
        () => new Function("event", decoded),
        `Invalid onclick JS in view "${name}": ${decoded}`
      );
    }
  }
});

test("PrepBoard branding + Hybrid Human Voice Normalizer & Neural Voice Scoring", () => {
  const { sandbox } = loadPrototypeHarness();
  assert.ok(protoHtml.includes("<title>PrepBoard"), "Page title rebranded to PrepBoard");
  sandbox.goTab("teacher");
  assert.equal(sandbox.document.getElementById("topTitle").textContent, "PrepBoard");

  // Spoken-Script Normalizer turns code symbols into human speech
  const spoken = sandbox.toNaturalSpeech("HashMap is O(1) -> stores {abc-123 -> txn_9} with @Transactional");
  assert.ok(spoken.includes("Hash Map"), spoken);
  assert.ok(spoken.includes("Big O of 1"), spoken);
  assert.ok(spoken.includes("goes to"), spoken);
  assert.ok(spoken.includes("transaction 9"), spoken);
  assert.ok(spoken.includes("at Transactional"), spoken);
  assert.ok(!spoken.includes("{") && !spoken.includes("}"), "No raw braces in spoken text");

  // Neural voice ranker prefers Google/Natural/Enhanced voices over robotic novelty voices
  const neuralScore = sandbox.scoreBrowserVoice({ name: "Google UK English Female", lang: "en-GB" });
  const naturalInScore = sandbox.scoreBrowserVoice({ name: "Microsoft Neerja Online (Natural)", lang: "en-IN" });
  const roboticScore = sandbox.scoreBrowserVoice({ name: "Albert", lang: "en-US" });
  assert.ok(naturalInScore > neuralScore, "Natural Indian English scores highest");
  assert.ok(neuralScore > roboticScore && roboticScore < -100, "Robotic novelty voices heavily penalized");

  // Voice Studio bottom sheet renders valid onclick attributes
  sandbox.openVoiceStudio();
  const sheetHtml = sandbox.document.getElementById("voiceSheet").innerHTML;
  assert.ok(sheetHtml.includes("Tutor Voice Studio"));
  assert.ok(sheetHtml.includes("Play Voice Sample"));
  assert.ok(sheetHtml.includes("Kore"));
  for (const m of [...sheetHtml.matchAll(/onclick="([^"]*)"/g)]) {
    const decoded = m[1].replace(/&quot;/g, '"').replace(/&amp;/g, "&");
    assert.doesNotThrow(() => new Function("event", decoded), `Invalid Voice Studio onclick: ${decoded}`);
  }
});

test("Classroom Whiteboard embeds Step 1 Hinglish YouTube lesson directly on board and steps into diagram", () => {
  const { sandbox } = loadPrototypeHarness();
  assert.equal(sandbox.__get("S.hinglish"), true, "Indian YouTube Hinglish mode enabled by default");
  const lessons = sandbox.__get("HINGLISH_LESSONS");
  for (const t of curriculum.topics.slice(0, 21)) {
    assert.ok(lessons[t.id] && lessons[t.id].bullets.length === 3 && lessons[t.id].spoken.length > 40, `Topic ${t.id} has Hinglish script`);
  }

  // Verify Time & Space Complexity strip renders on DSA topics
  sandbox.startTeacher("bigo");
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("⏱️ Time:") && sandbox.document.getElementById("screen").innerHTML.includes("💾 Space:"), "Time & Space Complexity strip renders on DSA topics");

  sandbox.startTeacher("payments");
  const step0Html = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(step0Html.includes("Board pe Samjho"), "Step 1 Hinglish badge written directly on whiteboard");
  assert.ok(step0Html.includes("Chalo aaj whiteboard pe"), "Natural generic Indian YouTube Hinglish narration");
  assert.ok(!step0Html.toLowerCase().includes("namaste"), "No hardcoded Namaste Ankita greeting");
  assert.ok(!step0Html.includes('class="bubble teacher"'), "No separate bulky text card above whiteboard in teach1");
  assert.equal(sandbox.__get("A.idx"), 0);

  // Step forward to animated diagram frame 1 on the same whiteboard
  sandbox.animStep(1);
  assert.equal(sandbox.__get("A.idx"), 1);
  const step1Html = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(step1Html.includes("STEP 2 OF 5"), "Combined intro + 4 diagram frames = 5 steps");
  assert.ok(step1Html.includes("Dekho board pe"), "Hinglish frame-by-frame narration active");
  assert.ok(step1Html.includes("<svg"), "Diagram SVG rendered cleanly");
});

test("Playback waits for full audio (no 9s mid-speech skip) & caches TTS + Vision API calls", async () => {
  const { sandbox } = loadPrototypeHarness();
  let ttsFetches = 0;
  let visionFetches = 0;
  let lastAudio = null;

  sandbox.__set("K.geminiKey", "test_key_only");
  sandbox.Audio = class {
    constructor(url) { this.url = url; this.playbackRate = 1; lastAudio = this; }
    async play() { return; }
    pause() {}
  };
  sandbox.fetch = async (url) => {
    if (String(url).includes("/v1beta/interactions")) {
      ttsFetches++;
      return {
        ok: true, status: 200,
        json: async () => ({ steps: [{ type: "model_output", content: [{ type: "audio", mime_type: "audio/wav", data: "UklGRg==" }] }] })
      };
    }
    visionFetches++;
    return {
      ok: true, status: 200,
      json: async () => ({
        candidates: [{
          content: {
            parts: [{
              text: JSON.stringify({
                verdict: "alone",
                score: 95,
                timeComplexity: "O(n)",
                spaceComplexity: "O(n)",
                spokenFeedback: "Shabaash! Clean one-pass HashMap code!",
                annotations: [{ yPercent: 40, type: "correct", label: "✓ Check before put", fix: "" }],
                strengthTags: ["HashMap"],
                struggleTags: []
              })
            }]
          }
        }]
      })
    };
  };

  // 1) TTS cache deduplicates repeated fetches (1 network call for 2 requests)
  const u1 = await sandbox.fetchGeminiTtsUrl("Chalo whiteboard pe samajhte hain!");
  const u2 = await sandbox.fetchGeminiTtsUrl("Chalo whiteboard pe samajhte hain!");
  assert.equal(u1, u2);
  assert.equal(ttsFetches, 1, "Second TTS request served from cache");

  // 2) Playback holds on Step 0 until audio.onended actually fires (no premature skip!)
  // Verify Time & Space Complexity strip renders on DSA topics
  sandbox.startTeacher("bigo");
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("⏱️ Time:") && sandbox.document.getElementById("screen").innerHTML.includes("💾 Space:"), "Time & Space Complexity strip renders on DSA topics");

  sandbox.startTeacher("payments");
  sandbox.animToggle();
  await new Promise((r) => setTimeout(r, 30));
  assert.equal(sandbox.__get("A.idx"), 0, "Still on Step 0 while audio is speaking");
  assert.ok(lastAudio && typeof lastAudio.onended === "function", "Audio element active with onended listener");
  // Now trigger real audio end -> advances cleanly to Step 1
  lastAudio.onended();
  await new Promise((r) => setTimeout(r, 30));
  assert.equal(sandbox.__get("A.idx"), 1, "Advanced cleanly to Step 1 ONLY after audio finished");
  sandbox.stopAnim();

  // 3) Paper Vision scan caches repeated grading on same photo (1 Vision call for 2 clicks)
  sandbox.openPaperScan("Two Sum");
  sandbox.__set("scanState.imageDataUrl", "data:image/jpeg;base64,SAMPLE123");
  await sandbox.analyzeScannedCode();
  await sandbox.analyzeScannedCode();
  assert.equal(visionFetches, 1, "Second Vision grade served from cache");
  assert.ok(sandbox.__get("scanState.result.provider").includes("Cached"));
});

test("DSA Problem Statements, 3-Level Talking Hints, Doubt Solver & In-App URL Context Reader (with caching)", async () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.openCourseDay(0);
  const dayHtml = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(dayHtml.includes("Given an integer array nums and an integer target"), "Full Two Sum problem statement rendered");
  assert.ok(dayHtml.includes("Ask Teacher Hint"), "Talking Teacher Hint button rendered");
  assert.ok(dayHtml.includes("Read &amp; Explain In-App") || dayHtml.includes("Read & Explain In-App"), "In-app reader button rendered");

  // Cycle 3 progressive Hinglish hints
  sandbox.askNextDsaHint("Two Sum");
  assert.equal(sandbox.__get("dsaHintLevel['Two Sum']"), 1);
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("Teacher Hint 1 of 3"));
  sandbox.askNextDsaHint("Two Sum");
  assert.equal(sandbox.__get("dsaHintLevel['Two Sum']"), 2);
  sandbox.askNextDsaHint("Two Sum");
  assert.equal(sandbox.__get("dsaHintLevel['Two Sum']"), 3);

  // Verify In-App Article Reader sends url_context tool and caches repeat opens
  let urlFetches = 0;
  let sentUrlContext = false;
  sandbox.__set("K.geminiKey", "test_key_only");
  sandbox.fetch = async (url, opts) => {
    urlFetches++;
    const body = JSON.parse(opts.body);
    if (body.tools && body.tools.some((t) => t.url_context)) sentUrlContext = true;
    return {
      ok: true, status: 200,
      json: async () => ({ candidates: [{ content: { parts: [{ text: "1) HashMap bucket O(1) lookup..." }] } }] })
    };
  };
  await sandbox.openArticleReader("collqa", "HashMap internals");
  assert.equal(sentUrlContext, true, "Gemini url_context tool sent for external article");
  assert.equal(urlFetches, 1);
  assert.ok(sandbox.document.getElementById("readerSheet").innerHTML.includes("HashMap bucket O(1)"));

  // Re-opening same article hits cache (0 additional API calls!)
  await sandbox.openArticleReader("collqa", "HashMap internals");
  assert.equal(urlFetches, 1, "Second article open served from cache");
  assert.ok(sandbox.document.getElementById("readerSheet").innerHTML.includes("Cached"));
});

test("Java Live-Coding Whiteboard (3 DSA problems + Interactive Checkpoints) & Gemini TTS 429 Dual-Model Rotation", async () => {
  const { sandbox } = loadPrototypeHarness();
  const walkthroughs = sandbox.__get("JAVA_WALKTHROUGHS");
  assert.equal(walkthroughs.length, 3, "3 flagship Java live-coding walkthroughs");

  // Render all 3 walkthroughs & test interactive checkpoint engagement on Two Sum Step 3
  for (const w of walkthroughs) {
    sandbox.openJavaWalkthrough(w.question);
    const html = sandbox.document.getElementById("screen").innerHTML;
    assert.ok(html.includes("Java Board") && html.includes("Live Dry-Run Variables"), `Rendered ${w.question}`);
    for (const m of [...html.matchAll(/onclick="([^"]*)"/g)]) {
      const decoded = m[1].replace(/&quot;/g, '"').replace(/&amp;/g, "&");
      assert.doesNotThrow(() => new Function("event", decoded), `Valid onclick in ${w.question}: ${decoded}`);
    }
  }

  sandbox.openJavaWalkthrough("Two Sum");
  sandbox.liveCodeJump(2); // Step 3 checkpoint
  let cpHtml = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(cpHtml.includes("Teacher Checks If You're Following"), "Checkpoint prompt rendered");
  sandbox.answerLiveCheckpoint(0);
  cpHtml = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(cpHtml.includes("Bilkul sahi!") && cpHtml.includes("Continue Writing Java"), "Correct checkpoint feedback & continue CTA");

  // Verify Gemini TTS dual-model 429 rotation (flash-lite-tts 429 -> flash-tts 200)
  const triedModels = [];
  sandbox.__set("K.geminiKey", "test_key_only");
  sandbox.fetch = async (url, opts) => {
    const body = JSON.parse(opts.body);
    triedModels.push(body.model);
    if (body.model === "gemini-3.8-flash-lite-tts") {
      return { ok: false, status: 429, json: async () => ({ error: { message: "Rate limit exceeded for m" } }) };
    }
    return {
      ok: true, status: 200,
      json: async () => ({ steps: [{ type: "model_output", content: [{ type: "audio", mime_type: "audio/wav", data: "UklGRg==" }] }] })
    };
  };
  const audioUrl = await sandbox.fetchGeminiTtsUrl("Rate limit rotation test");
  assert.ok(audioUrl.startsWith("data:audio/wav;base64,"));
  assert.deepEqual(triedModels, ["gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts"]);
});

test("Prepare Lesson pre-caches ONLY deterministic slides (0 repeat calls, switches pill to Ready 5/5)", async () => {
  const { sandbox } = loadPrototypeHarness();
  let calls = 0;
  sandbox.__set("K.geminiKey", "test_key_only");
  sandbox.fetch = async () => {
    calls++;
    return {
      ok: true, status: 200,
      json: async () => ({ steps: [{ type: "model_output", content: [{ type: "audio", mime_type: "audio/wav", data: "UklGRg==" }] }] })
    };
  };

  // Whiteboard lesson (Payments: 1 intro + 4 diagram frames = 5 deterministic slides)
  sandbox.startTeacher("payments");
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("Prepare (0/5)"), "Shows Prepare (0/5) before caching");
  await sandbox.prepareActiveWhiteboard();
  assert.equal(calls, 5, "Fetched exactly the 5 deterministic slides (never re-teach branches)");
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("Ready 5/5"), "Header updates to ⚡ Ready 5/5");

  // Re-running prepareActiveWhiteboard makes ZERO new network calls!
  await sandbox.prepareActiveWhiteboard();
  assert.equal(calls, 5, "0 extra calls when already cached");

  // Java Live Code (Two Sum: 5 deterministic code narration steps)
  sandbox.openJavaWalkthrough("Two Sum");
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("Prepare (0/5)"));
  await sandbox.prepareActiveLiveCode();
  assert.equal(calls, 10, "Fetched exactly 5 deterministic live-code narration slides");
  assert.ok(sandbox.document.getElementById("screen").innerHTML.includes("Ready 5/5"));
});

test("Strict Hinglish OFF enforces 100% pure English across DSA hints, Java Live Code, Paper Scan & Whiteboards", async () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.__set("S.hinglish", false);
  sandbox.render();

  const HINGLISH_LEAK_RE = /\b(dekho|dekhiye|samjho|samajhiye|pehle|kya|hai|hain|bhai|yaar|shabaash|phod|mast|chaliye|karo|kijiye|aapne|hoga|hota|toh|kyunki|matlab|yaani)\b/i;

  // 1) Language & tone prompt instruction enforces pure English
  const instr = sandbox.languageAndToneInstruction();
  assert.match(instr, /100% pure, clear English/i);
  assert.match(instr, /do NOT use any Hindi or Hinglish/i);

  // 2) Top bar pill clearly indicates English Only
  assert.equal(sandbox.document.getElementById("hinglishPill").textContent, "💬 English Only");

  // 3) Curated + generic DSA hints have zero Hinglish leaks
  for (const q of ["Two Sum", "Valid Parentheses", "Longest Substring Without Repeating Characters", "3Sum", "Merge Intervals"]) {
    const det = sandbox.dsaDetailFor(q);
    for (const hint of det.hints) {
      assert.equal(HINGLISH_LEAK_RE.test(hint), false, `Hinglish leaked in English-only DSA hint for ${q}: ${hint}`);
    }
  }

  // 4) Java Live Code walkthroughs (notes, captions, checkpoints, feedback) have zero Hinglish leaks
  for (const id of ["two_sum", "longest_sub", "valid_parens"]) {
    sandbox.selectLiveWalkthrough(id);
    const w = sandbox.getLiveWalkthrough();
    for (let i = 0; i < w.steps.length; i++) {
      sandbox.liveCodeJump(i);
      const html = sandbox.document.getElementById("screen").innerHTML;
      assert.equal(HINGLISH_LEAK_RE.test(html), false, `Hinglish leaked in English-only Java Live Code (${id} step ${i})`);
      if (w.steps[i].checkpoint) {
        sandbox.answerLiveCheckpoint(w.steps[i].checkpoint.correct);
        const fbHtml = sandbox.document.getElementById("screen").innerHTML;
        assert.equal(HINGLISH_LEAK_RE.test(fbHtml), false, `Hinglish leaked in English-only checkpoint feedback (${id} step ${i})`);
      }
    }
  }

  // 5) Demo Paper Scan (buggy + clean) has zero Hinglish leaks
  sandbox.__set("scanState.imageDataUrl", "data:image/jpeg;base64,/9j/4AAQ");
  for (const kind of ["buggy", "clean"]) {
    sandbox.__set("scanState.sampleKind", kind);
    await sandbox.analyzeScannedCode();
    const fb = sandbox.__get("scanState.result.spokenFeedback");
    assert.equal(HINGLISH_LEAK_RE.test(fb), false, `Hinglish leaked in English-only paper scan (${kind}): ${fb}`);
  }

  // 6) Classroom Whiteboard intro + frames have zero Hinglish leaks
  sandbox.startTeacher("bigo");
  const wbFrames = sandbox.__get("A.anim.frames");
  for (const fr of wbFrames) {
    assert.equal(HINGLISH_LEAK_RE.test(fr.caption), false, `Hinglish leaked in whiteboard caption: ${fr.caption}`);
    assert.equal(HINGLISH_LEAK_RE.test(fr.note || ""), false, `Hinglish leaked in whiteboard note: ${fr.note}`);
  }
});

test("Balanced Hinglish ON enforces respectful classroom mentor tone with zero slang across Paper Scan & prompts", async () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.__set("S.hinglish", true);
  sandbox.render();

  const SLANG_RE = /\b(bhai|yaar|bro|dude|mast|phod|shabaash|arey|ekdam|zabardast)\b/i;

  // Prompt explicitly bans informal slang and asks for balanced semi-formal Hinglish
  const instr = sandbox.languageAndToneInstruction();
  assert.match(instr, /balanced, respectful Hinglish/i);
  assert.match(instr, /STRICTLY avoid/i);

  // Demo Paper Scan (buggy + clean) uses polite respectful Hinglish with zero slang
  sandbox.__set("scanState.imageDataUrl", "data:image/jpeg;base64,/9j/4AAQ");
  for (const kind of ["buggy", "clean"]) {
    sandbox.__set("scanState.sampleKind", kind);
    await sandbox.analyzeScannedCode();
    const fb = sandbox.__get("scanState.result.spokenFeedback");
    assert.equal(SLANG_RE.test(fb), false, `Informal slang found in Hinglish paper scan (${kind}): ${fb}`);
    assert.match(fb, /aap|dekhiye|kijiye|bahut achha/i, `Expected respectful Hinglish tone in paper scan (${kind})`);
  }

  // HINGLISH_LESSONS & Java Live Code Hinglish feedback have zero slang
  const lessons = sandbox.__get("HINGLISH_LESSONS");
  for (const [k, v] of Object.entries(lessons)) {
    assert.equal(SLANG_RE.test(v.spoken || ""), false, `Informal slang in HINGLISH_LESSONS.${k}: ${v.spoken}`);
  }
  const wts = sandbox.__get("JAVA_WALKTHROUGHS");
  for (const w of wts) {
    for (const st of w.steps) {
      assert.equal(SLANG_RE.test(st.captionHi || ""), false, `Informal slang in ${w.id} captionHi`);
      if (st.checkpoint) {
        assert.equal(SLANG_RE.test(st.checkpoint.rightHi || ""), false, `Informal slang in ${w.id} rightHi`);
        assert.equal(SLANG_RE.test(st.checkpoint.wrongHi || ""), false, `Informal slang in ${w.id} wrongHi`);
      }
    }
  }
});

test("Learn Hub starts with Today's Goals and 4 Focus Tracks (guided, dsa, javacode, backend)", () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.goTab("learn");
  const guidedHtml = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(guidedHtml.includes("Today's Goals") || guidedHtml.includes("Aaj ke Goals"), "Shows Today's Goals card at top");
  assert.ok(guidedHtml.includes("DSA Goals") && guidedHtml.includes("Java Live Code") && guidedHtml.includes("Java &amp; Backend"), "Shows clear Focus Track cards");
  assert.equal(sandbox.__get("S.activeTrack"), "guided");

  // Switching to DSA track filters strictly to DSA topics
  sandbox.selectLearnTrack("dsa");
  assert.equal(sandbox.__get("S.activeTrack"), "dsa");
  const dsaHtml = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(dsaHtml.includes("Big-O") && dsaHtml.includes("HashMap"), "DSA track renders DSA topics");
  assert.equal(dsaHtml.includes("Spring Boot"), false, "DSA track does not clutter with non-DSA Spring Boot topics");

  // Switching to Java Live Code track renders interactive Java Live-Coding Whiteboard directly
  sandbox.selectLearnTrack("javacode");
  assert.equal(sandbox.__get("S.activeTrack"), "javacode");
  const jcHtml = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(jcHtml.includes("Java Board") && jcHtml.includes("Live Dry-Run Variables"), "Java Live Code track renders interactive board");

  // Switching to Java & Backend track filters to Backend/Java/Design topics
  sandbox.selectLearnTrack("backend");
  assert.equal(sandbox.__get("S.activeTrack"), "backend");
  const beHtml = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(beHtml.includes("Spring Boot") && beHtml.includes("MySQL"), "Backend track renders Backend topics");
});

test("All 83 DSA problems have real full problem statements, examples & constraints (including Climbing Stairs)", () => {
  const { sandbox } = loadPrototypeHarness();
  const allQs = sandbox.__get("ALL_DSA_QUESTIONS");
  assert.equal(allQs.length, 83, "83 real coding problems (excluding mock interview rows)");
  assert.ok(allQs.includes("Climbing Stairs"), "Climbing Stairs is in Paper Scan selector");

  for (const q of allQs) {
    const det = sandbox.dsaDetailFor(q);
    assert.ok(det.statement && det.statement.length > 40, `Real statement for ${q}`);
    assert.equal(/^Solve "/.test(det.statement), false, `No generic placeholder for ${q}: ${det.statement}`);
    assert.ok(det.example && det.example.length > 8, `Real example for ${q}`);
    assert.ok(det.constraints && det.constraints.length > 8, `Real constraints for ${q}`);
  }

  const cs = sandbox.dsaDetailFor("Climbing Stairs");
  assert.match(cs.statement, /staircase.*1 step or 2 steps/i);
  assert.match(cs.example, /n = 3/);
});

test("Paper Scan detects missing Time & Space Complexity and runs Voice Complexity Follow-Up", async () => {
  const { sandbox } = loadPrototypeHarness();
  sandbox.__set("scanState.imageDataUrl", "data:image/jpeg;base64,/9j/4AAQ");

  // 1) Buggy sample (missing Time & Space on paper) -> triggers Missing Complexity voice card
  sandbox.__set("scanState.sampleKind", "buggy");
  sandbox.__set("S.hinglish", false);
  await sandbox.analyzeScannedCode();
  const resBuggy = sandbox.__get("scanState.result");
  assert.equal(resBuggy.timeComplexityWritten, false);
  assert.equal(resBuggy.spaceComplexityWritten, false);
  assert.match(resBuggy.complexityPrompt, /Time and Space Complexity/i);
  sandbox.openPaperScan("Two Sum");
  sandbox.__set("scanState.result", resBuggy);
  sandbox.render();
  const html = sandbox.document.getElementById("screen").innerHTML;
  assert.ok(html.includes("Missing on Paper: Time &amp; Space Complexity"), "Shows missing complexity follow-up card");
  assert.ok(html.includes("Speak Complexity"), "Shows voice mic button for complexity answer");

  // 2) Submitting accurate spoken complexity answer verifies and boosts Competency Graph Big-O axis
  const beforeBigO = sandbox.__get("S.competencyGraph.axes.complexity");
  sandbox.document.getElementById("complexityAnsBox").value = "Time is O(n) and Space is O(n)";
  await sandbox.submitComplexityAnswer();
  assert.equal(sandbox.__get("scanState.complexityVerified"), true);
  assert.ok(sandbox.__get("S.competencyGraph.axes.complexity") > beforeBigO, "Big-O competency axis increased");

  // 3) Clean sample (includes Time O(n), Space O(n) on paper) -> no missing complexity prompt
  sandbox.__set("scanState.sampleKind", "clean");
  await sandbox.analyzeScannedCode();
  const resClean = sandbox.__get("scanState.result");
  assert.equal(resClean.timeComplexityWritten, true);
  assert.equal(resClean.spaceComplexityWritten, true);
  assert.equal(resClean.complexityPrompt, "");
});

test("All 7 Material 3 themes apply cleanly and persist via setTheme/cycleTheme", () => {
  const { sandbox } = loadPrototypeHarness();
  const themes = sandbox.__get("APP_THEMES");
  assert.equal(themes.length, 7);
  for (const t of themes) {
    sandbox.setTheme(t.id);
    assert.equal(sandbox.__get("S.themeMode"), t.id);
  }
  sandbox.openThemePicker();
  const sheetHtml = sandbox.document.getElementById("themeSheet").innerHTML;
  assert.ok(sheetHtml.includes("Ocean Indigo") && sheetHtml.includes("AMOLED Pitch") && sheetHtml.includes("Royal Amethyst"));
});

test("QA Bug-Fix Regression Suite: Rich Markdown/LaTeX XSS safety, Today Goal #2 isolation, Flashcard Due no-skip, Quiz axes, Big-O single-missing & double-score guard", async () => {
  const { sandbox } = loadPrototypeHarness();

  // 1) renderRichText parses Markdown + LaTeX while escaping XSS
  const rich = sandbox.renderRichText("### Heading\nUse **HashMap** for $O(\\log n)$ and `equals()` <script>alert(1)</script>");
  assert.ok(rich.includes("<h4>Heading</h4>"), "Renders markdown heading");
  assert.ok(rich.includes("<strong>HashMap</strong>"), "Renders bold");
  assert.ok(rich.includes("<code>O(log n)</code>"), "Renders inline LaTeX");
  assert.ok(rich.includes("<code>equals()</code>"), "Renders inline code");
  assert.equal(rich.includes("<script>"), false, "Escapes raw script tags");

  // 2) Answering Two Sum Java Live Code checkpoint does NOT mark Day 4 Longest Consecutive Sequence done
  sandbox.__set("S.done", { "0": true, "1": true, "2": true });
  sandbox.openJavaWalkthrough("Two Sum");
  sandbox.liveCodeJump(2);
  sandbox.answerLiveCheckpoint(0);
  const goals = sandbox.getTodayGoals();
  const goal2 = goals.find((g) => g.id === "code");
  assert.equal(goal2.done, false, "Two Sum checkpoint must not mark unrelated Day 4 DSA goal done");

  // 3) Flashcard Due filter does not skip next card on Knew it
  sandbox.__set("flashCat", "Due");
  sandbox.__set("flashIdx", 0);
  sandbox.rateFlash(0, true, 52);
  assert.equal(sandbox.__get("flashIdx"), 0, "flashIdx stays at 0 in Due filter so shifted next card is shown");

  // 4) Quiz axis classification maps Spring/SQL/Payments/K8s accurately
  assert.equal(sandbox.axisForCategory("Why does @Transactional fail on self-invocation?"), "java");
  assert.equal(sandbox.axisForCategory("Difference between WHERE and HAVING in MySQL"), "data");
  assert.equal(sandbox.axisForCategory("What does a Readiness probe control?"), "design");
  assert.equal(sandbox.axisForCategory("How does idempotency prevent double charges?"), "data");

  // 5) Complexity evaluator handles spoken phrases, single-missing dimension, and prevents score farming
  sandbox.__set("S.hinglish", false);
  sandbox.__set("scanState.question", "Two Sum");
  sandbox.__set("scanState.result", {
    timeComplexity: "O(n)",
    spaceComplexity: "O(1)",
    timeComplexityWritten: true,
    spaceComplexityWritten: false,
    complexityPrompt: "Space missing"
  });
  sandbox.document.getElementById("complexityAnsBox").value = "O of 1 constant";
  const axBefore = sandbox.__get("S.competencyGraph.axes.complexity");
  await sandbox.submitComplexityAnswer();
  assert.equal(sandbox.__get("scanState.complexityVerified"), true, "Single-missing Space O(1) passes without repeating Time");
  const axAfterFirst = sandbox.__get("S.competencyGraph.axes.complexity");
  assert.equal(axAfterFirst, axBefore + 8);
  await sandbox.submitComplexityAnswer();
  assert.equal(sandbox.__get("S.competencyGraph.axes.complexity"), axAfterFirst, "Re-submitting verified complexity does not farm extra score");

  // 6) Bank search updates #bankList without resetting entire #screen
  sandbox.goTab("practice");
  sandbox.__set("practiceSub", "bank");
  sandbox.render();
  sandbox.updateBankSearch("idempotency");
  assert.ok(sandbox.document.getElementById("bankList").innerHTML.toLowerCase().includes("idempotency"));
});












