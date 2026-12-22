/* Lets the site run in a normal browser (for editing and testing).
   Inside the Android app, the real "Android" object already exists and this file does nothing. */
(function () {
  if (window.Android) return;
  const store = {
    get: k => { try { return localStorage.getItem(k); } catch (_) { return null; } },
    set: (k, v) => { try { localStorage.setItem(k, v); } catch (_) { } },
    del: k => { try { localStorage.removeItem(k); } catch (_) { } },
    keys: () => { try { return Object.keys(localStorage); } catch (_) { return []; } }
  };
  const call = (id, url, init) => {
    fetch(url, init).then(async r => window.onNative(id, r.status, await r.text()))
      .catch(e => window.onNative(id, 0, String(e)));
  };
  window.Android = {
    allWords: () => '[' + store.keys().filter(k => k.startsWith('qw:')).map(k => store.get(k)).join(',') + ']',
    findWord: w => store.get('qw:' + w.toLowerCase()) || '',
    saveWord: (w, data) => { store.set('qw:' + w.toLowerCase(), data); return true; },
    deleteWord: w => store.del('qw:' + w.toLowerCase()),
    hasKey: () => !!store.get('key'),
    setKey: k => store.set('key', k.trim()),
    getModel: () => store.get('model') || '',
    setModel: m => store.set('model', m.trim()),
    getMode: () => store.get('mode') || 'fast',
    setMode: m => store.set('mode', m),
    getPref: k => store.get('p_' + k) || '',
    setPref: (k, v) => store.set('p_' + k, v),
    isFloatingButtonEnabled: () => store.get('floatingButton') === '1',
    toggleFloatingButton: () => {
      const enabled = store.get('floatingButton') !== '1';
      store.set('floatingButton', enabled ? '1' : '0');
      if (window.onFloatingButtonChanged) window.onFloatingButtonChanged();
    },
    request: (id, path, body) => call(id, 'https://generativelanguage.googleapis.com/v1beta/' + path, body
      ? { method: 'POST', headers: { 'x-goog-api-key': store.get('key') || '', 'Content-Type': 'application/json' }, body }
      : { headers: { 'x-goog-api-key': store.get('key') || '' } }),
    fetch: (id, url) => call(id, url),
    speak: text => { try { const u = new SpeechSynthesisUtterance(text); u.lang = 'en-US'; speechSynthesis.cancel(); speechSynthesis.speak(u); } catch (_) { } },
    toast: text => {
      const d = document.createElement('div');
      d.textContent = text;
      d.style.cssText = 'position:fixed;bottom:80px;left:50%;transform:translateX(-50%);background:#17252a;color:#fff;padding:8px 16px;border-radius:20px;z-index:9';
      document.body.append(d);
      setTimeout(() => d.remove(), 2000);
    },
    ready: () => {
      const t = new URLSearchParams(location.search).get('text'); // add.html?text=word
      if (t && window.setText) window.setText(t);
    },
    closeScreen: () => { location.href = 'index.html'; },
    openApp: tab => { location.href = 'index.html?tab=' + encodeURIComponent(tab); },
    exportData: (name, data) => {
      const a = document.createElement('a');
      a.href = URL.createObjectURL(new Blob([data], { type: 'application/json' }));
      a.download = name;
      a.click();
    },
    importData: () => {
      const i = document.createElement('input');
      i.type = 'file';
      i.onchange = () => i.files[0] && i.files[0].text().then(t => window.onImport(t));
      i.click();
    }
  };
})();
