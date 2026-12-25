// All diary content is inserted with textContent: transcripts and tags are never parsed as HTML.
const SDK = 'https://www.gstatic.com/firebasejs/13.5.1';
const $ = (id) => document.getElementById(id);
let token = null; // Returns the current ID token.

function element(tag, text, className) {
  const node = document.createElement(tag);
  if (text !== undefined && text !== null) node.textContent = text;
  if (className) node.className = className;
  return node;
}

async function get(path) {
  const response = await fetch(path, { headers: { Authorization: `Bearer ${await token()}` } });
  if (response.status === 401) throw new Error('This account has no access to the admin page.');
  if (!response.ok) throw new Error(`The server answered ${response.status}.`);
  return response.json();
}

const MOODS = {
  very_good: '😄 very good', good: '🙂 good', neutral: '😐 neutral', bad: '🙁 bad', very_bad: '😢 very bad',
  excited: '🤩 excited', loved: '🥰 loved', grateful: '🙏 grateful', proud: '😎 proud', calm: '😌 calm',
  amused: '😂 amused', thoughtful: '🤔 thoughtful', surprised: '😮 surprised', tired: '😴 tired',
  anxious: '😰 anxious', angry: '😠 angry', sick: '🤒 sick',
};

function card(video) {
  const article = element('article');
  const left = element('div');
  const play = element('button', 'Load video');
  play.onclick = async () => {
    try {
      const playback = await get(`/v1/videos/${video.id}/playback`);
      const player = element('video');
      player.controls = true;
      player.src = playback.video_url;
      play.replaceWith(player);
    } catch (e) {
      $('message').textContent = e.message;
    }
  };
  left.append(play);

  const right = element('div');
  right.append(element('h2', new Date(video.recorded_at).toLocaleString()));
  right.append(element('div',
    `${Math.round(video.duration_ms / 1000)} s · ${video.status} · language: ${video.language ?? 'not detected'}`, 'meta'));
  const place = video.location;
  if (place) {
    right.append(element('div',
      `${place.place_name ?? ''} ${place.lat}, ${place.lon} (${place.precision === 'exact' ? 'exact' : 'approximate'})`, 'meta'));
  }
  if (video.transcript === null) right.append(element('p', 'No transcript.', 'note'));
  else right.append(element('div', video.transcript || 'No speech was recognised.', 'transcript'));

  right.append(element('div',
    `Mood detected: ${MOODS[video.mood.detected] ?? 'none'} · chosen by you: ${MOODS[video.mood.user] ?? 'none'}`));
  if (video.mood_edits.length) {
    right.append(element('div', 'Mood changes: ' + video.mood_edits
      .map((e) => `${new Date(e.created_at).toLocaleString()} → ${MOODS[e.mood] ?? 'automatic'}`).join('; '), 'meta'));
  }

  const tags = element('div');
  for (const tag of video.tags) {
    const detail = tag.source === 'auto' ? ` · auto ${tag.confidence?.toFixed(2) ?? ''}` : ' · yours';
    tags.append(element('span', tag.name + detail, 'tag'));
  }
  right.append(tags);

  for (const step of video.steps.filter((s) => s.status === 'failed')) {
    right.append(element('div', `${step.step} failed after ${step.attempts} attempts: ${step.error}`, 'error'));
  }
  if (video.log.length) {
    const details = element('details');
    details.append(element('summary', `Processing log (${video.log.length})`));
    for (const entry of video.log) {
      details.append(element('div',
        `${new Date(entry.created_at).toLocaleString()} · ${entry.step} · ${entry.model ?? ''} · ${entry.duration_ms} ms`, 'meta'));
      details.append(element('pre',
        [entry.input && `Input:\n${entry.input}`, entry.output && `Output:\n${entry.output}`, entry.error && `Error:\n${entry.error}`]
          .filter(Boolean).join('\n\n')));
    }
    right.append(details);
  }
  article.append(left, right);
  return article;
}

async function loadEvents() {
  const { items } = await get('/admin/api/events');
  $('events').textContent = items.length ? items.map((e) =>
    [new Date(e.at).toLocaleString(), `build ${e.app_build}`, e.name, e.video_id?.slice(0, 8), e.detail]
      .filter(Boolean).join(' · ')).join('\n') : 'No events.';
}

async function load() {
  $('message').textContent = 'Loading…';
  $('videos').replaceChildren();
  try {
    await loadEvents();
    const { items } = await get('/admin/api/videos');
    $('videos').replaceChildren(...items.map(card));
    $('message').textContent = items.length ? `${items.length} recordings` : 'No uploaded recordings.';
    $('refresh').hidden = false;
  } catch (e) {
    $('message').textContent = e.message;
  }
}

function signedOut() {
  token = null;
  $('videos').replaceChildren();
  $('events').textContent = '';
  $('who').textContent = '';
  $('refresh').hidden = $('signout').hidden = true;
}

const config = await (await fetch('/admin/config')).json();
$('refresh').onclick = load;
if (config.devLogin) {
  $('dev').hidden = false;
  $('dev').onsubmit = (event) => {
    event.preventDefault();
    const value = $('devtoken').value.trim();
    token = async () => value;
    load();
  };
} else {
  const { initializeApp } = await import(`${SDK}/firebase-app.js`);
  const { getAuth, GoogleAuthProvider, onAuthStateChanged, signInWithPopup, signOut } =
    await import(`${SDK}/firebase-auth.js`);
  const auth = getAuth(initializeApp(config));
  $('signin').onclick = () =>
    signInWithPopup(auth, new GoogleAuthProvider()).catch((e) => { $('message').textContent = e.message; });
  $('signout').onclick = () => signOut(auth);
  onAuthStateChanged(auth, (user) => {
    $('signin').hidden = !!user;
    if (!user) return signedOut();
    token = () => user.getIdToken();
    $('who').textContent = user.email;
    $('signout').hidden = false;
    load();
  });
}
