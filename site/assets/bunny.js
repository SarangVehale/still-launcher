/* The bunny on the home page: its pose follows what is on screen. Nothing is stored or sent. */
'use strict';
const pal = document.getElementById('pal');
const face = document.getElementById('face');
const say = document.getElementById('say');
const spots = [...document.querySelectorAll('[data-pose]')];
const end = document.querySelector('.home-end');
let shown = 'sit', pose = 'sit', line = say.textContent, active = spots[0], idle, quiet;

function hop() { face.classList.remove('hop'); void face.offsetWidth; face.classList.add('hop'); }

/* On a narrow screen the bubble only shows for a moment after it changes. */
function talk(text) {
  say.textContent = text;
  pal.classList.add('talk');
  clearTimeout(quiet);
  quiet = setTimeout(() => pal.classList.remove('talk'), 2400);
}

function show(name, text) {
  if (name !== shown) {
    face.replaceChildren(document.querySelector('#poses [data-name="' + name + '"] svg').cloneNode(true));
    shown = name;
    hop();
  }
  talk(text);
}

/* The part nearest the middle of the screen sets the pose. The bunny leaves when the page ends,
   where another one is waiting. */
function read() {
  const middle = innerHeight / 2;
  let best, distance = Infinity;
  for (const spot of spots) {
    const box = spot.getBoundingClientRect();
    const d = Math.abs((box.top + box.bottom) / 2 - middle);
    if (d < distance) { distance = d; best = spot; }
  }
  pal.classList.toggle('away', end.getBoundingClientRect().top < innerHeight * 0.8);
  if (best !== active) {
    active = best;
    pose = best.dataset.pose;
    line = best.dataset.say;
    show(pose, line);
  }
}

function wake() {
  if (shown === 'nap') show(pose, line);
  clearTimeout(idle);
  idle = setTimeout(() => show('nap', 'Still here. Take your time.'), 12000);
}

addEventListener('scroll', () => { read(); wake(); }, { passive: true });
addEventListener('resize', read);
addEventListener('pointerdown', wake);
addEventListener('pointermove', wake, { passive: true });
addEventListener('keydown', wake);

let gone = 0;
document.addEventListener('visibilitychange', () => {
  if (document.hidden) gone = Date.now();
  else if (gone && Date.now() - gone > 1500) { wake(); hop(); talk('You are back.'); }
});

document.getElementById('hop').addEventListener('click', () => {
  wake();
  hop();
  talk('Hehe.');
  setTimeout(() => { if (say.textContent === 'Hehe.') say.textContent = line; }, 1500);
});

pal.hidden = false;
read();
wake();
