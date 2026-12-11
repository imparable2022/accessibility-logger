// Parser de los diagnósticos vistos en el snapshot público de TalkBack 16.2.
export function createTalkBackReader({ appPackage, talkBackPid, loggerPid, afterSeconds = 0 }) {
  let session, expiresAt = 0, scope = false, lastSequence = 0, gestures = 0, speech = 0, confirmedFocus = 0;
  return function consume(line) {
    const row = /^(\d+(?:\.\d+)?)\s+(\d+)\s+\d+\s+[A-Z]\s+(\S+?)\s*:\s?(.*)$/.exec(line);
    if (!row || Number(row[1]) < afterSeconds) return null;
    const [, stamp, pid, tag, body] = row;
    const logcatTime = Number(stamp);
    const source = { logcat_time_s: logcatTime };
    if (tag === "A11yFocusLog") {
      if (loggerPid && pid !== String(loggerPid)) return null;
      let item;
      try { item = JSON.parse(body); } catch { return null; }
      if (!item || item.schema !== 1 || typeof item.session !== "string" ||
          !Number.isSafeInteger(item.sequence)) return null;
      if (item.kind === "capture_started") {
        session = item.session; expiresAt = logcatTime + 600; scope = false; lastSequence = item.sequence;
        gestures = 0; speech = 0; confirmedFocus = 0;
        return { ...source, source: "logger", ...item };
      }
      if (!session || item.session !== session || item.sequence <= lastSequence) return null;
      lastSequence = item.sequence;
      if (item.kind === "capture_stopped") {
        session = undefined; scope = false;
        return { ...source, source: "logger", ...item, talkback_gestures: gestures,
          talkback_speech_fragments: speech, confirmed_focus_events: confirmedFocus,
          talkback_diagnostics: gestures || speech ? "detected" : "not_observed" };
      }
      if (item.kind === "focus_gained" || item.kind === "focus_cleared" ||
          item.kind === "window_changed" || item.redacted) scope = false;
      if (item.kind === "current_focus") {
        scope = item.package === appPackage && !!item.class && !item.redacted &&
          item.state !== "not_confirmed";
        if (scope) confirmedFocus++;
      }
      if (item.package !== appPackage) return null;
      return { ...source, source: "logger", ...item };
    }
    if (!session || logcatTime >= expiresAt || !scope || !talkBackPid || pid !== String(talkBackPid)) return null;
    if (tag === "GestureController") {
      const g = /^Recognized gesture id:\s*(-?\d+)\s*\[(.*?)\]\s*,\s*action:\s*\[(.*?)\]\s*$/.exec(body);
      if (!g) return null;
      gestures++;
      return { ...source, source: "talkback", kind: "gesture", session,
        gesture_id: Number(g[1]), gesture: g[2], action: g[3] };
    }
    if (tag === "SpeechControllerImpl") {
      const s = /^Speaking fragment text="(.*)", utteranceId=([^,\s]+), TtsSpan=.*$/.exec(body);
      if (!s) return null;
      speech++;
      return { ...source, source: "talkback", kind: "speech_submitted", session,
        utterance_id: s[2], text: s[1] };
    }
    return null;
  };
}
