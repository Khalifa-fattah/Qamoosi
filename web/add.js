'use strict';
const flow = addFlow(document.getElementById('root'), {
  onSaved: () => Android.closeScreen(),
  openSettings: () => Android.openApp('settings')
});
document.getElementById('close').addEventListener('click', () => Android.closeScreen());
window.setText = text => flow.start(text);
Android.ready();
