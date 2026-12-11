'use strict';
const flow = addFlow(document.getElementById('root'), {
  compact: true,
  onSaved: () => Android.closeScreen(),
  openSettings: () => Android.openApp('settings')
});
document.getElementById('close').addEventListener('click', () => Android.closeScreen());
window.setText = text => {
  const clean = tidy(text);
  if (!clean || clean.length > 60 || clean.split(/\s+/).length > 6
      || /https?:\/\/|www\./i.test(clean)) {
    Android.toast('انسخ كلمة واحدة فقط، وليس نصاً أو رابطاً');
    return;
  }
  flow.start(clean);
};
Android.ready();
