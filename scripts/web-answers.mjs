// Writes app/src/androidTest/assets/web-answers.json: what the web app's core version says and shows for the
// same labels and questions. Usage: node scripts/web-answers.mjs <the web's voai-core.js> <its version>
import { readFileSync, writeFileSync } from 'node:fs';
import vm from 'node:vm';

const [script, version] = process.argv.slice(2);
vm.runInThisContext(readFileSync(script, 'utf8'));

const today = { year: 2026, month: 11, day: 28 };
const box = { x: 500, y: 300, w: 250, h: 60 };
const strip = (expiry) => ({
  reading: {
    ...VoAICore.emptyReading(), name: 'Dolo 650', ingredient: 'paracetamol', expiry, labelId: VoAICore.labelIdOf('Dolo 650', expiry),
    lines: [{ text: 'Dolo 650', score: 0.99, box }], frame: { width: 1280, height: 720 },
  },
  quality: { sharpness: 300, contrast: 60, brightness: 120, motion: 2 },
});
const fresh = strip({ year: 2027, month: 2, day: null });
const old = strip({ year: 2026, month: 8, day: null });

const cases = [
  { name: 'expiry in English', capture: fresh, said: [['When does this expire?', 'en-IN']] },
  { name: 'expired', capture: old, said: [['When does this expire?', 'en-IN']] },
  { name: 'expiry in Hindi', capture: fresh, said: [['इसकी एक्सपायरी कब है', 'hi-IN']] },
  { name: 'expiry in Telugu', capture: fresh, said: [['దీని గడువు ఎప్పుడు ముగుస్తుంది', 'te-IN']] },
  { name: 'expiry in Kannada', capture: old, said: [['ಇದರ ಅವಧಿ ಯಾವಾಗ ಮುಗಿಯುತ್ತದೆ', 'kn-IN']] },
  { name: 'count', capture: fresh, count: { count: 6, empty: 4, strips: 1, why: null }, said: [['How many are left?', 'en-IN']] },
  { name: 'emergency', capture: old, said: [['I can not breathe please help', 'en-IN']] },
];

for (const c of cases) {
  const spoken = [];
  const views = [];
  const assistant = VoAICore.createAssistant({
    capture: async () => structuredClone(c.capture),
    countTablets: c.count ? async () => c.count : null,
    agent: null,
    say: async (text) => { spoken.push(text); return 'end'; },
    stopSpeaking: () => {}, sleep: async () => {}, now: () => 0, timer: () => () => {}, today: () => today,
    cloud: async () => ({ error: 'unavailable' }), cloudState: () => ({ enabled: false, keyConfigured: false, online: true }),
    dial: () => false, onView: (v) => views.push(v), log: () => {}, using: () => {},
  });
  for (const [text, sttLang] of c.said) await assistant.hear({ text, sttLang, probability: 1 });
  Object.assign(c, { spoken, view: views.at(-1) });
}

writeFileSync(new URL('../app/src/androidTest/assets/web-answers.json', import.meta.url), `${JSON.stringify({ version, today, cases }, null, 1)}\n`);
console.log(cases.map((c) => `${c.name}: ${c.spoken[0]}`).join('\n'));
