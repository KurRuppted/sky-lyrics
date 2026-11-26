#!/usr/bin/env node
// Fake Tunebox bridge for testing Sky Lyrics without Tunebox.
// Speaks bridge protocol 1 on ws://127.0.0.1:<port> (default 5544).
// Keys: p = pause/resume, s = seek +10 s, n = next song, q = quit.
// The songs and their "lyrics" are made-up placeholder text.
import http from 'node:http';
import crypto from 'node:crypto';

const port = Number(process.argv[process.argv.indexOf('--port') + 1]) || 5544;

function wordSong(id, title) {
  const phrases = [
    'blocks of light across the sky', 'we built a tower out of sand', 'the creepers sing a quiet song',
    'torches flicker in the night', 'follow rivers to the sea', 'diamonds hiding far below',
    'every sunrise starts again', 'lanterns floating overhead', 'a village sleeping in the hills',
    'the nether hums beneath our feet', 'together on the highest peak', 'and the music never ends',
  ];
  let t = 2000;
  const lines = phrases.map((text) => {
    const words = text.split(' ').map((w) => {
      const d = 280 + w.length * 60;
      const word = { startMs: t, endMs: t + d, text: w };
      t += d;
      return word;
    });
    const line = { startMs: words[0].startMs, endMs: t, text, words, romanized: null, translated: null };
    t += 1200;
    return line;
  });
  return { track: { id, title, artists: ['Fake Artist'], album: 'Test Album', durationMs: 60000 }, timing: 'word', lines };
}

function lineSong(id, title) {
  const texts = ['this song only has line timing', 'so the whole line lights at once', 'with a long gap coming next', 'and then it comes back after the break'];
  const starts = [1500, 5500, 9500, 24000];
  const lines = texts.map((text, i) => ({ startMs: starts[i], endMs: starts[i] + 3000, text, romanized: null, translated: null }));
  return { track: { id, title, artists: ['Other Artist'], album: 'Test Album', durationMs: 45000 }, timing: 'line', lines };
}

const songs = [wordSong('fake-1', 'Sky Test Song'), lineSong('fake-2', 'Line Timing Song')];
let songIndex = 0;
let playing = true;
let basePos = 0;
let baseAt = Date.now();
const clients = new Set();

const position = () => Math.min(songs[songIndex].track.durationMs, playing ? basePos + (Date.now() - baseAt) : basePos);
const setPos = (p) => { basePos = p; baseAt = Date.now(); };

function frame(text) {
  const payload = Buffer.from(text, 'utf8');
  const len = payload.length;
  const header = len < 126 ? Buffer.from([0x81, len])
    : len < 65536 ? Buffer.from([0x81, 126, len >> 8, len & 255])
    : Buffer.concat([Buffer.from([0x81, 127, 0, 0, 0, 0]), Buffer.from([(len >>> 24) & 255, (len >>> 16) & 255, (len >>> 8) & 255, len & 255])]);
  return Buffer.concat([header, payload]);
}
const send = (sock, obj) => { if (!sock.destroyed) sock.write(frame(JSON.stringify(obj))); };
const broadcast = (obj) => clients.forEach((s) => send(s, obj));

const playbackMsg = () => ({ type: 'playback', trackId: songs[songIndex].track.id, isPlaying: playing, positionMs: Math.round(position()), at: Date.now() });
function songMsgs() {
  const s = songs[songIndex];
  return [
    { type: 'track', track: s.track },
    { type: 'lyrics', trackId: s.track.id, state: 'synced', timing: s.timing, lines: s.lines },
    playbackMsg(),
  ];
}

const server = http.createServer((req, res) => { res.writeHead(426); res.end('WebSocket only'); });
server.on('upgrade', (req, sock) => {
  const key = req.headers['sec-websocket-key'];
  if (!key) { sock.destroy(); return; }
  const accept = crypto.createHash('sha1').update(key + '258EAFA5-E914-47DA-95CA-C5AB0DC85B11').digest('base64');
  sock.write(`HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ${accept}\r\n\r\n`);
  clients.add(sock);
  console.log(`client connected (${clients.size})`);
  sock.on('data', (buf) => {
    const opcode = buf[0] & 0x0f;
    if (opcode === 0x8) { sock.end(Buffer.from([0x88, 0])); }
    if (opcode === 0x9) { sock.write(Buffer.from([0x8a, 0])); }
  });
  const drop = () => { if (clients.delete(sock)) console.log(`client left (${clients.size})`); };
  sock.on('close', drop);
  sock.on('error', drop);
  send(sock, { type: 'hello', app: 'tunebox', version: 'fake-1.0', protocol: 1 });
  songMsgs().forEach((m) => send(sock, m));
});
server.listen(port, '127.0.0.1', () => console.log(`fake Tunebox bridge on ws://127.0.0.1:${port}  (p pause, s seek +10s, n next song, q quit)`));

setInterval(() => {
  const s = songs[songIndex];
  if (playing && position() >= s.track.durationMs) { songIndex = (songIndex + 1) % songs.length; setPos(0); songMsgs().forEach(broadcast); return; }
  if (playing) broadcast(playbackMsg());
}, 1000);

if (process.stdin.isTTY) process.stdin.setRawMode(true);
process.stdin.setEncoding('utf8');
process.stdin.on('data', (k) => {
  if (k === 'p') { setPos(position()); playing = !playing; console.log(playing ? 'playing' : 'paused'); broadcast(playbackMsg()); }
  if (k === 's') { setPos(Math.min(songs[songIndex].track.durationMs, position() + 10000)); console.log('seek', Math.round(position() / 1000) + 's'); broadcast(playbackMsg()); }
  if (k === 'n') { songIndex = (songIndex + 1) % songs.length; setPos(0); console.log('now playing', songs[songIndex].track.title); songMsgs().forEach(broadcast); }
  if (k === 'q' || k === '\u0003') process.exit(0);
});
