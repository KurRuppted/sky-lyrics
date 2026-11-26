# Fake Tunebox bridge

Stands in for Tunebox so Sky Lyrics can be tested without it. It speaks bridge
protocol 1 on `ws://127.0.0.1:5544` and plays two made-up songs: one with word
timing, one with line timing and a long instrumental gap.

```
node tools/fake-bridge/fake-bridge.mjs            # port 5544
node tools/fake-bridge/fake-bridge.mjs --port 5545
```

Keys in its window: `p` pause/resume, `s` seek +10 s, `n` next song, `q` quit.
No dependencies; needs Node 22 or newer.
