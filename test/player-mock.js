Date.prototype.getHours = () => Number(new URLSearchParams(location.search).get('hour') ?? 8);
Math.random = () => 0;
window.testPlayers = [];
window.YT = { Player: class {
  constructor(frame, { events }) {
    this.frame = frame;
    this.events = events;
    const url = new URL(frame.src);
    this.autoplay = url.searchParams.get('autoplay') === '1';
    this.muted = url.searchParams.get('mute') === '1';
    this.embedStart = url.searchParams.get('start');
    this.actualId = url.pathname.split('/').pop();
    this.requestedId = this.actualId;
    this.pauses = 0;
    this.frame.src = 'about:blank';
    window.testPlayers.push(this);
    queueMicrotask(() => events.onReady({ target: this }));
  }
  getIframe() { return this.frame; }
  getVideoData() { return { video_id: this.actualId }; }
  getDuration() { return 900; }
  mute() { this.muted = true; }
  playVideo() {}
  pauseVideo() { this.pauses++; }
  loadVideoById({ videoId, startSeconds }) {
    this.requestedId = videoId;
    this.requestedStart = startSeconds ?? null;
    if (!this.defer) this.actualId = videoId;
  }
  destroy() { this.frame.remove(); }
} };
