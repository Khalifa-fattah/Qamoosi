'use strict';
const view = document.getElementById('view');
const TITLES = { words: 'قاموسي', review: 'المراجعة', tests: 'الاختبارات', settings: 'الإعدادات' };
let tab = 'words';
let sub = null;          // name of the inner screen (word, add, session) or null
let search = '';
let screenNo = 0;        // lets delayed timers know the screen changed
let reverse = false;     // quiz direction: Arabic -> English
let cameFrom = null;     // 'learned' when a word was opened from the learned folder
const MASTERED = 5;      // memory level from which a word counts as learned
const isMastered = e => isReady(e) && (e.box || 0) >= MASTERED;
const hideLearned = () => Android.getPref('hideLearned') !== '0';

const applyAppearance = () => {
  const dark = Android.getPref('darkMode') === '1';
  const size = Number(Android.getPref('fontSize') || 16);
  document.documentElement.classList.toggle('dark', dark);
  document.body.style.fontSize = Math.max(14, Math.min(22, size)) + 'px';
};
applyAppearance();

function paint(title, ...nodes) {
  screenNo++;
  document.getElementById('title').textContent = title;
  document.getElementById('back').hidden = !sub;
  view.replaceChildren(...nodes.flat().filter(Boolean));
  window.scrollTo(0, 0);
}
function openTab(name) {
  tab = TITLES[name] ? name : 'words';
  sub = null;
  cameFrom = null;
  for (const b of document.querySelectorAll('#nav button')) b.classList.toggle('on', b.dataset.tab === tab);
  ({ words: wordsScreen, review: reviewScreen, tests: testsScreen, settings: settingsScreen })[tab]();
}
window.openTab = openTab;
window.goBack = () => {
  if (sub === 'word' && cameFrom === 'learned') { learnedScreen(); return true; }
  if (sub) { openTab(tab); return true; }
  if (tab !== 'words') { openTab('words'); return true; }
  return false;
};
/* Refresh lists only; never interrupt a test or half-typed settings. */
window.onAppResume = () => {
  if (!sub && (tab === 'words' || tab === 'review')) openTab(tab);
  else if (!sub && tab === 'settings' && window.onFloatingButtonChanged) window.onFloatingButtonChanged();
};
document.getElementById('back').addEventListener('click', () => window.goBack());
for (const b of document.querySelectorAll('#nav button')) b.addEventListener('click', () => openTab(b.dataset.tab));

const shuffle = a => {
  a = a.slice();
  for (let i = a.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [a[i], a[j]] = [a[j], a[i]];
  }
  return a;
};
/* Due words first, then the ones forgotten most often, otherwise random. */
const weakestFirst = words => shuffle(words).sort((a, b) => (isDue(b) - isDue(a)) || ((b.lapses || 0) - (a.lapses || 0)) || ((a.box || 0) - (b.box || 0)));
const meaning = e => e.meanings[0].ar;

/* ---------- words ---------- */
function wordsScreen() {
  const words = db.all().sort((a, b) => (b.added || 0) - (a.added || 0));
  const pending = words.filter(e => !isReady(e));
  const hide = hideLearned();
  const learned = hide ? words.filter(isMastered) : [];
  const shown = hide ? words.filter(e => !isMastered(e)) : words;
  const listBox = h('div', {});
  const fill = () => {
    const q = search.trim().toLowerCase();
    // searching looks in every word, including the learned folder
    const base = q ? words : shown;
    const found = base.filter(e => !q || e.word.toLowerCase().includes(q) || (e.meanings || []).some(m => m.ar.includes(q)))
      .sort((a, b) => (isDue(b) - isDue(a)) || ((b.lapses || 0) - (a.lapses || 0)) || ((b.added || 0) - (a.added || 0)));
    const nodes = [];
    if (!q && learned.length) {
      nodes.push(h('button', { type: 'button', class: 'item folder', onclick: () => learnedScreen() },
        h('span', {}, h('span', { class: 'w' }, '📁 learned'), h('span', { class: 'm' }, 'الكلمات المتقنة')),
        h('span', { class: 'badge' }, learned.length)));
    }
    for (const e of found.slice(0, 300)) nodes.push(wordItem(e, null));
    if (!words.length) nodes.push(h('div', { class: 'card' }, h('b', {}, 'لا توجد كلمات بعد'),
      h('p', {}, 'في المتصفح: ظلّل الكلمة، ثم اختر «أضف للقاموس» من القائمة (قد تجده تحت ⋮).'),
      h('p', { class: 'muted' }, 'أو ظلّل الكلمة ← «مشاركة» ← «أضف للقاموس».')));
    else if (!found.length && !(learned.length && !q)) nodes.push(h('p', { class: 'muted center' }, 'لا نتائج.'));
    if (found.length > 300) nodes.push(h('p', { class: 'muted center' }, 'استخدم البحث لإظهار بقية الكلمات.'));
    listBox.replaceChildren(...nodes);
  };
  paint(TITLES.words,
    button('＋ إضافة كلمة', () => addScreen(''), 'primary wide'),
    pending.length ? button('ترجم الكلمات المعلّقة (' + pending.length + ')', ev => translatePending(ev.target, pending), 'wide') : null,
    words.length ? h('input', { type: 'search', placeholder: 'بحث في ' + words.length + ' كلمة', value: search, 'aria-label': 'بحث', oninput: ev => { search = ev.target.value; fill(); } }) : null,
    listBox);
  fill();
}

function wordItem(e, from) {
  return h('button', { type: 'button', class: 'item', onclick: () => wordScreen(e.word, from) },
    h('span', {}, h('span', { class: 'w en' }, e.word), h('span', { class: 'm' }, isReady(e) ? meaning(e) : 'بانتظار الترجمة')),
    !isReady(e) ? h('span', { class: 'badge due' }, 'معلّقة') : isDue(e) ? h('span', { class: 'badge due' }, 'للمراجعة') : h('span', { class: 'badge' }, 'مستوى ' + (e.box || 0)));
}

function learnedScreen() {
  sub = 'learned';
  cameFrom = null;
  const list = db.all().filter(isMastered).sort((a, b) => (b.added || 0) - (a.added || 0));
  paint('learned',
    h('p', { class: 'muted center' }, 'كلمات وصلت لمستوى الإتقان (' + list.length + '). تبقى في المراجعة والاختبارات، وتعود للقائمة الرئيسية إذا نسيتها.'),
    list.length ? list.map(e => wordItem(e, 'learned')) : h('div', { class: 'card center muted' }, 'لا توجد كلمات متقنة الآن.'));
}

async function translatePending(btn, pending) {
  btn.disabled = true;
  const mine = screenNo;
  let ok = 0, failed = 0, lastError = '';
  for (let i = 0; i < pending.length; i++) {
    if (mine !== screenNo) return; // user left the screen: stop
    btn.textContent = 'جاري الترجمة ' + (i + 1) + ' من ' + pending.length;
    const word = pending[i].word;
    try {
      const result = await lookup(word);
      const still = db.find(word);
      if (still && !isReady(still)) { saveTranslation(result, word); ok++; }
    } catch (err) {
      failed++;
      lastError = err.message;
      if (!/لم أجد/.test(err.message)) break; // network / key / quota: stop here
    }
  }
  Android.toast(failed ? 'تُرجمت ' + ok + '. ' + lastError : 'تُرجمت ' + ok + ' كلمة');
  if (mine === screenNo) openTab('words');
}

function addScreen(text) {
  sub = 'add';
  const box = h('div', {});
  paint('إضافة كلمة', box);
  const flow = addFlow(box, { onSaved: () => openTab('words'), openSettings: () => openTab('settings') });
  if (text) flow.start(text); else flow.focus();
}


function wordScreen(word, from) {
  const e = db.find(word);
  if (!e) return openTab('words');
  sub = 'word';
  cameFrom = from || null;
  paint('تفاصيل الكلمة',
    entryView(e, {
      onSynonym: s => addScreen(s),
      onEdit: (i, text) => { e.meanings[i].ar = text; db.save(e); wordScreen(word, from); },
      onDelete: i => { e.meanings.splice(i, 1); db.save(e); wordScreen(word, from); }
    }),
    isReady(e) ? h('p', { class: 'muted center' }, 'المستوى ' + (e.box || 0) + ' من ' + (INTERVALS.length - 1) + ' • ' +
      (isDue(e) ? 'جاهزة للمراجعة' : 'المراجعة القادمة: ' + new Date(e.due).toLocaleDateString('ar-EG'))) : null,
    h('div', { class: 'row stretch' },
      button(isReady(e) ? 'تحديث الترجمة' : 'ترجم الآن', () => refreshWord(e.word), 'primary'),
      button('حذف الكلمة', () => { if (confirm('حذف «' + e.word + '»؟')) { db.remove(e.word); openTab('words'); } }, 'danger')));
}

async function refreshWord(word) {
  sub = 'word';
  paint('تحديث الترجمة', h('div', { class: 'spin' }), h('p', { class: 'muted center en' }, word));
  const mine = screenNo;
  try {
    const result = await lookup(word);
    if (mine !== screenNo) return;
    paint('تحديث الترجمة', entryView(result),
      button('حفظ', () => { const saved = saveTranslation(result, word); if (saved) wordScreen(saved.word); }, 'primary wide'),
      button('إلغاء', () => wordScreen(word), 'wide'));
  } catch (err) {
    if (mine !== screenNo) return;
    paint('تحديث الترجمة', h('div', { class: 'notice bad' }, err.message),
      button('حاول مرة أخرى', () => refreshWord(word), 'primary wide'),
      button('رجوع', () => wordScreen(word), 'wide'));
  }
}

/* ---------- review ---------- */
function reviewScreen() {
  const words = db.all().filter(isReady);
  const due = words.filter(isDue);
  const next = words.filter(e => !isDue(e)).sort((a, b) => a.due - b.due)[0];
  const repeated = words.filter(e => (e.lapses || 0) > 0).sort((a, b) => (b.lapses || 0) - (a.lapses || 0));
  let duration = 10;
  const limit = h('select', { 'aria-label': 'مدة الجلسة', onchange: ev => { duration = Number(ev.target.value); } },
    h('option', { value: '5' }, 'جلسة سريعة — 5 كلمات'),
    h('option', { value: '10' }, 'جلسة متوسطة — 10 كلمات'),
    h('option', { value: '20' }, 'جلسة طويلة — 20 كلمة'));
  paint(TITLES.review,
    h('div', { class: 'stats' },
      h('div', { class: 'card' }, h('b', {}, due.length), 'للمراجعة'),
      h('div', { class: 'card' }, h('b', {}, words.filter(e => e.box >= 1 && e.box < 5).length), 'قيد التعلّم'),
      h('div', { class: 'card' }, h('b', {}, words.filter(e => e.box >= 5).length), 'متقنة')),
    h('div', { class: 'card' }, h('b', {}, 'جلسة مراجعة'), limit,
      due.length ? button('ابدأ المراجعة', () => flashcards(weakestFirst(due).slice(0, duration), 'المراجعة'), 'primary wide')
      : h('div', { class: 'card center' }, words.length ? 'لا توجد كلمات مستحقة الآن 👏' : 'أضف كلمات لتبدأ المراجعة.',
        next ? h('div', { class: 'muted' }, 'أقرب مراجعة: ' + new Date(next.due).toLocaleString('ar-EG', { dateStyle: 'medium', timeStyle: 'short' })) : null)),
    repeated.length ? button('كرر الكلمات التي أخطأت بها (' + Math.min(repeated.length, duration) + ')', () => flashcards(repeated.slice(0, duration), 'كلمات متكررة'), 'wide') : null,
    h('p', { class: 'muted' }, 'التكرار المتباعد: كل إجابة صحيحة تبعد موعد الكلمة (1، 3، 7، 14، 30 يوماً...)، والكلمة التي تنساها تعود بسرعة.'));
}

/* ---------- flashcards ---------- */
function flashcards(cards, title) {
  const queue = cards.slice();
  const missed = new Set();
  const total = cards.length;
  let finished = 0;
  sub = 'session';
  const front = () => {
    if (!queue.length) return results(title, total - missed.size, total, [...missed], () => openTab(tab));
    const e = queue[0];
    paint(title,
      h('p', { class: 'muted center' }, (finished + 1) + ' من ' + total),
      h('div', { class: 'card flash center' }, h('div', { class: 'big en', style: 'text-align:center' }, e.word),
        h('div', {}, h('span', { class: 'muted' }, e.phonetic || ''), ' ', say(e.word))),
      button('اقلب البطاقة', back, 'primary wide'));
  };
  const back = () => {
    const e = queue[0];
    const answer = g => {
      grade(e.word, g);
      queue.shift();
      if (g === 0 && !missed.has(e.word)) { missed.add(e.word); queue.push(e); } // one more try at the end
      else finished++;
      front();
    };
    paint(title, h('div', { class: 'card flash center' },
        h('div', { class: 'en muted', style: 'text-align:center' }, e.word),
        e.meanings.map(m => h('div', { class: 'ar-big' }, m.pos ? h('span', { class: 'pos' }, m.pos) : null, ' ', m.ar))),
      h('div', { class: 'row stretch' },
        button('لم أعرفها', () => answer(0), 'danger'),
        button('صعبة', () => answer(1)),
        button('عرفتها', () => answer(2), 'primary')));
  };
  front();
}

function results(title, score, total, missed, again) {
  sub = 'session';
  paint(title,
    h('div', { class: 'card center' }, h('div', { class: 'muted' }, 'نتيجتك'), h('div', { class: 'big' }, h('bdi', { dir: 'ltr' }, score + ' / ' + total))),
    missed.length ? h('div', { class: 'card' }, h('b', {}, 'راجع هذه الكلمات'),
      missed.map(w => db.find(w)).filter(Boolean).map(e => h('div', { class: 'meaning' }, h('div', { class: 'en' }, h('b', {}, e.word)), h('div', {}, meaning(e))))) : null,
    button('تم', again, 'primary wide'));
}

/* ---------- tests ---------- */
/* One word per distinct meaning, so a question never has two right answers. */
function distinct(words) {
  const seen = new Set();
  return words.filter(e => !seen.has(meaning(e)) && seen.add(meaning(e)));
}

function testsScreen() {
  const words = db.all().filter(isReady);
  const unique = distinct(words).length;
  const card = (name, text, min, have, go) => h('div', { class: 'card' }, h('b', {}, name), h('div', { class: 'muted' }, text),
    have >= min ? button('ابدأ', go, 'primary wide') : h('div', { class: 'notice' }, 'تحتاج ' + min + ' كلمات مترجمة على الأقل (لديك ' + have + ').'));
  const direction = h('select', { 'aria-label': 'اتجاه الأسئلة', onchange: ev => { reverse = ev.target.value === '1'; } },
    h('option', { value: '0' }, 'السؤال بالإنجليزي والاختيارات بالعربي'),
    h('option', { value: '1' }, 'السؤال بالعربي والاختيارات بالإنجليزي'));
  direction.value = reverse ? '1' : '0';
  const mc = card('اختيار من متعدد', 'حتى 10 أسئلة.', 4, unique, () => multipleChoice());
  mc.insertBefore(h('div', { class: 'row' }, direction), mc.lastChild);
  paint(TITLES.tests, mc,
    card('بطاقات تقليب', 'تدريب حر على 15 كلمة، الأضعف أولاً.', 1, words.length, () => flashcards(weakestFirst(words).slice(0, 15), 'بطاقات تقليب')),
    card('مطابقة القوائم', 'صِل كل كلمة بمعناها.', 3, unique, () => matching()));
}

function multipleChoice() {
  const all = distinct(shuffle(db.all().filter(isReady)));
  const questions = weakestFirst(all).slice(0, 10);
  const missed = [];
  let i = 0;
  sub = 'session';
  const ask = () => {
    if (i >= questions.length) return results('اختيار من متعدد', questions.length - missed.length, questions.length, missed, () => openTab('tests'));
    const e = questions[i];
    const options = shuffle([e, ...shuffle(all.filter(o => o.word !== e.word)).slice(0, 3)]);
    const label = o => reverse ? o.word : meaning(o);
    let answered = false;
    const next = button('التالي', () => { i++; ask(); }, 'primary wide');
    next.hidden = true;
    const buttons = options.map(o => h('button', { type: 'button', class: 'opt' + (reverse ? ' en' : ''), onclick: ev => {
      if (answered) return;
      answered = true;
      const right = o.word === e.word;
      ev.currentTarget.classList.add(right ? 'right' : 'wrong');
      buttons[options.indexOf(e)].classList.add('right');
      if (!right) missed.push(e.word);
      grade(e.word, right ? 2 : 0);
      next.hidden = false;
      next.scrollIntoView({ block: 'nearest' });
    } }, label(o)));
    paint('اختيار من متعدد',
      h('p', { class: 'muted center' }, (i + 1) + ' من ' + questions.length),
      h('div', { class: 'card center' }, reverse ? h('div', { class: 'big', style: 'font-size:28px' }, meaning(e))
        : [h('div', { class: 'big en', style: 'text-align:center' }, e.word), say(e.word)]),
      buttons, next);
  };
  ask();
}

function matching() {
  const picked = weakestFirst(distinct(shuffle(db.all().filter(isReady)))).slice(0, 10);
  const rounds = [];
  while (picked.length) rounds.push(picked.splice(0, 5));
  if (rounds.length > 1 && rounds[rounds.length - 1].length < 3) {
    while (rounds[rounds.length - 1].length < 3) rounds[rounds.length - 1].push(rounds[0].pop());
  }
  const total = rounds.reduce((n, r) => n + r.length, 0);
  const missed = new Set();
  let r = 0;
  sub = 'session';
  const round = () => {
    if (r >= rounds.length) return results('مطابقة القوائم', total - missed.size, total, [...missed], () => openTab('tests'));
    const words = rounds[r];
    let left = words.length, first = null, locked = false;
    const make = (e, english) => {
      const b = h('button', { type: 'button', class: 'pair' + (english ? ' en' : ''), onclick: () => pick(b, e, english) }, english ? e.word : meaning(e));
      return b;
    };
    const pick = (b, e, english) => {
      if (locked) return;
      if (!first || first.english === english) {
        if (first) first.b.classList.remove('sel');
        first = { b, e, english };
        b.classList.add('sel');
        return;
      }
      const a = first;
      first = null;
      a.b.classList.remove('sel');
      if (a.e.word === e.word) {
        for (const x of [a.b, b]) { x.classList.add('done'); x.disabled = true; }
        if (!missed.has(e.word)) grade(e.word, 2);
        if (--left === 0) {
          const mine = screenNo;
          setTimeout(() => { if (mine === screenNo) { r++; round(); } }, 700);
        }
      } else {
        const wrong = (english ? e : a.e).word; // the English word that was matched wrongly
        missed.add(wrong);
        grade(wrong, 0);
        locked = true;
        for (const x of [a.b, b]) x.classList.add('miss');
        setTimeout(() => { for (const x of [a.b, b]) x.classList.remove('miss'); locked = false; }, 650);
      }
    };
    paint('مطابقة القوائم',
      h('p', { class: 'muted center' }, 'الجولة ' + (r + 1) + ' من ' + rounds.length),
      h('div', { class: 'match', dir: 'ltr' },
        h('div', {}, shuffle(words).map(e => make(e, true))),
        h('div', { dir: 'rtl' }, shuffle(words).map(e => make(e, false)))));
  };
  round();
}

/* ---------- settings & backup ---------- */
function settingsScreen() {
  const status = h('div', { class: 'muted', role: 'status' });
  const floatingStatus = h('div', { class: 'muted', role: 'status' });
  const floatingToggle = button('', () => Android.toggleFloatingButton(), 'wide primary');
  const refreshFloatingButton = () => {
    const enabled = Android.isFloatingButtonEnabled();
    floatingToggle.textContent = enabled ? 'إيقاف الزر العائم' : 'تشغيل الزر العائم';
    floatingStatus.textContent = enabled
      ? 'الزر العائم مفعل. اسحبه إلى علامة × لإيقافه.'
      : 'شغّله من هنا أو من زر قاموسي في مركز التحكم.';
  };
  window.onFloatingButtonChanged = refreshFloatingButton;
  refreshFloatingButton();
  const backupPassword = h('input', { type: 'password', placeholder: 'كلمة مرور النسخة المشفرة', autocomplete: 'new-password', 'aria-label': 'كلمة مرور النسخة المشفرة' });
  const dark = h('label', { class: 'check' },
    h('input', { type: 'checkbox', checked: Android.getPref('darkMode') === '1', onchange: ev => {
      Android.setPref('darkMode', ev.target.checked ? '1' : '0');
      applyAppearance();
    } }), h('span', {}, 'الوضع الداكن'));
  const size = h('input', { type: 'range', min: '14', max: '22', step: '1', value: Android.getPref('fontSize') || '16', 'aria-label': 'حجم الخط',
    oninput: ev => { Android.setPref('fontSize', ev.target.value); applyAppearance(); } });
  const test = button('اختبر الترجمة', async () => {
    test.disabled = true;
    status.textContent = 'جاري الاختبار...';
    const mine = screenNo;
    const t0 = Date.now();
    try {
      await lookup('book');
      status.textContent = '✓ تعمل (' + ((Date.now() - t0) / 1000).toFixed(1) + ' ثانية).';
    } catch (err) {
      status.textContent = '✗ ' + err.message + (err.detail ? ' — ' + err.detail : '');
    }
    test.disabled = false;
  }, 'wide');
  paint(TITLES.settings,
    h('div', { class: 'card' }, h('b', {}, 'طريقة الترجمة'), h('div', { class: 'muted' }, 'ترجمة فورية مجانية عبر الإنترنت. لا يحتاج التطبيق إلى مفتاح ذكاء اصطناعي.'), test, status),
    h('div', { class: 'card' }, h('b', {}, 'الزر العائم'), floatingToggle, floatingStatus),
    h('div', { class: 'card' }, h('b', {}, 'المظهر والخصوصية'), dark,
      h('div', { class: 'muted' }, 'حجم الخط'), size),
    h('div', { class: 'card' }, h('b', {}, 'القائمة الرئيسية'),
      h('label', { class: 'check', for: 'hide' }, h('input', { type: 'checkbox', id: 'hide', checked: hideLearned(), onchange: ev => Android.setPref('hideLearned', ev.target.checked ? '1' : '0') }),
        h('span', {}, 'إخفاء الكلمات المتقنة (المستوى ' + MASTERED + ' فأعلى) ووضعها في مجلد learned'))),
    h('div', { class: 'card' }, h('b', {}, 'النسخ الاحتياطي'),
      h('div', { class: 'muted' }, 'صدّر كلماتك من وقت لآخر. حذف التطبيق يحذف الكلمات. الملف لا يحتوي على المفتاح.'),
      button('تصدير الكلمات', () => {
        Android.exportData('qamoosi-' + new Date().toISOString().slice(0, 10) + '.json', JSON.stringify({ app: 'qamoosi', words: db.all() }));
      }, 'wide'),
      backupPassword,
      button('تصدير نسخة مشفرة', async () => {
        if (!backupPassword.value) { Android.toast('أدخل كلمة مرور للنسخة المشفرة'); return; }
        try {
          const salt = crypto.getRandomValues(new Uint8Array(16));
          const iv = crypto.getRandomValues(new Uint8Array(12));
          const material = await crypto.subtle.importKey('raw', new TextEncoder().encode(backupPassword.value), 'PBKDF2', false, ['deriveKey']);
          const key = await crypto.subtle.deriveKey({ name: 'PBKDF2', salt, iterations: 150000, hash: 'SHA-256' }, material, { name: 'AES-GCM', length: 256 }, false, ['encrypt']);
          const plain = new TextEncoder().encode(JSON.stringify({ app: 'qamoosi', words: db.all() }));
          const encrypted = await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, key, plain);
          const bytes = b => btoa(String.fromCharCode(...new Uint8Array(b)));
          Android.exportData('qamoosi-encrypted-' + new Date().toISOString().slice(0, 10) + '.json',
            JSON.stringify({ app: 'qamoosi', encrypted: true, salt: bytes(salt), iv: bytes(iv), data: bytes(encrypted) }));
          Android.toast('تم إنشاء نسخة مشفرة');
        } catch (_) { Android.toast('تعذّر تشفير النسخة'); }
      }, 'wide'),
      button('استيراد نسخة', () => Android.importData(), 'wide'),
      button('حذف جميع الكلمات', () => {
        if (!confirm('هل تريد حذف جميع الكلمات نهائياً؟')) return;
        for (const e of db.all()) db.remove(e.word);
        Android.toast('تم حذف جميع الكلمات');
        openTab('words');
      }, 'wide danger')),
    h('div', { class: 'card' }, h('b', {}, 'طرق الإضافة السريعة'),
      h('p', {}, '١. ظلّل الكلمة ← «أضف للقاموس» (قد تجدها تحت ⋮).'),
      h('p', {}, '٢. ظلّل الكلمة ← «مشاركة» ← «أضف للقاموس».'),
      h('p', {}, '٣. اكتب كلمة عربية في خيار «إضافة كلمة» فتظهر لك اقتراحات إنجليزية.'),
      h('p', {}, '٤. شغّل الزر العائم من الإعدادات أو أضف زر «قاموسي» إلى مركز التحكم. عند النسخ، اضغط الزر لفتح الكلمة؛ اسحبه إلى علامة × لإيقافه.')));
}

/* Merges a backup: new words are added, newer copies replace older ones. */
window.onImport = async text => {
  let parsed;
  try { parsed = JSON.parse(text); }
  catch (_) { Android.toast('الملف ليس نسخة صالحة'); return; }
  if (parsed.encrypted) {
    const password = prompt('أدخل كلمة مرور النسخة المشفرة');
    if (!password) return;
    try {
      const fromBytes = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));
      const material = await crypto.subtle.importKey('raw', new TextEncoder().encode(password), 'PBKDF2', false, ['deriveKey']);
      const key = await crypto.subtle.deriveKey({ name: 'PBKDF2', salt: fromBytes(parsed.salt), iterations: 150000, hash: 'SHA-256' },
        material, { name: 'AES-GCM', length: 256 }, false, ['decrypt']);
      const decrypted = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: fromBytes(parsed.iv) }, key, fromBytes(parsed.data));
      parsed = JSON.parse(new TextDecoder().decode(decrypted));
    } catch (_) { Android.toast('تعذّر فك التشفير — تحقق من كلمة المرور'); return; }
  }
  let words;
  try { words = parsed.words; if (!Array.isArray(words)) throw 0; }
  catch (_) { Android.toast('الملف ليس نسخة صالحة'); return; }
  const num = v => Number.isFinite(v) ? v : 0;
  let count = 0;
  for (const w of words) {
    if (!w || typeof w.word !== 'string' || !w.word.trim()) continue;
    const old = db.find(w.word.trim());
    if (old && num(old.updated) >= num(w.updated)) continue;
    const entry = Object.assign(clean(w), { added: num(w.added), box: Math.max(0, Math.min(INTERVALS.length - 1, Math.round(num(w.box)))), due: num(w.due), reps: num(w.reps), lapses: num(w.lapses) });
    if (Android.saveWord(entry.word, JSON.stringify(Object.assign(entry, { updated: num(w.updated) })))) count++;
  }
  Android.toast('تم استيراد ' + count + ' كلمة');
  openTab('words');
};

openTab(new URLSearchParams(location.search).get('tab') || 'words');
Android.ready();
