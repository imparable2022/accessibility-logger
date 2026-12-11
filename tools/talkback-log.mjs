import { spawn, spawnSync } from 'node:child_process';
import { createInterface } from 'node:readline';
import { createTalkBackReader } from './talkback-reader.mjs';

const [appPackage, serial, talkBackPackage = 'com.google.android.marvin.talkback'] = process.argv.slice(2);
const validPackage = s => /^[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+$/.test(s ?? '');
if (!validPackage(appPackage) || !validPackage(talkBackPackage) || (serial && !/^[\w.:\-]+$/.test(serial))) {
  console.error('Uso: node tools/talkback-log.mjs paquete.de.prueba [serial-ADB] [paquete-TalkBack]');
  process.exit(2);
}
const device = serial ? ['-s', serial] : [];
function adb(...args) {
  const run = spawnSync('adb', [...device, ...args], { encoding: 'utf8', windowsHide: true, timeout: 10000 });
  return run.status === 0 ? run.stdout.trim() : '';
}
const phoneEpoch = Number(adb('shell', 'date', '+%s'));
if (!Number.isSafeInteger(phoneEpoch) || phoneEpoch < 1000000000) {
  console.error('ADB no pudo consultar el reloj. Revisá conexión USB y dispositivo autorizado.');
  process.exit(1);
}
const loggerPid = adb('shell', 'pidof', '-s', 'io.github.imparable2022.accessibilitylogger');
if (!/^\d+$/.test(loggerPid)) {
  console.error('Abrí Accessibility Logger en el teléfono antes de iniciar el lector.');
  process.exit(1);
}
const talkBackPid = adb('shell', 'pidof', '-s', talkBackPackage);
if (!/^\d+$/.test(talkBackPid)) {
  console.error('No se pudo identificar el proceso de TalkBack. Solo se mostrará el foco.');
}
const consume = createTalkBackReader({ appPackage, loggerPid, talkBackPid: /^\d+$/.test(talkBackPid) ? talkBackPid : '',
  afterSeconds: phoneEpoch + 1 });
const child = spawn('adb', [...device, 'logcat', '-v', 'epoch', '-T', '1',
  'A11yFocusLog:I', 'GestureController:V', 'SpeechControllerImpl:V', '*:S'],
  { windowsHide: true, stdio: ['ignore', 'pipe', 'inherit'] });
const records = createInterface({ input: child.stdout, crlfDelay: Infinity });
const ready = setTimeout(() => console.error('Listo: iniciá una captura nueva en Accessibility Logger.'), 1100);
records.on('line', line => {
  const record = consume(line);
  if (record) process.stdout.write(JSON.stringify(record) + '\n');
});
child.on('error', err => { console.error(err.message); process.exitCode = 1; });
child.on('close', code => { clearTimeout(ready); if (code) process.exitCode = code; });
process.once('SIGINT', () => { child.kill(); records.close(); });
