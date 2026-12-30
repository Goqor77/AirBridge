'use strict';
const byId = id => document.getElementById(id);
const status = msg => { byId('status').textContent = msg; };
let context = null;
function refresh() {
  const connected = !!context?.getCurrentSession();
  byId('load').disabled = !connected;
  byId('end').disabled = !connected;
  status(connected ? 'Cast-сессия подключена. Для подтверждения нативного приёмника проверьте экран ТВ.' : 'Выберите телевизор кнопкой Cast.');
}
window.__onGCastApiAvailable = available => {
  if (!available) { status('Google Cast SDK недоступен в браузере.'); return; }
  byId('configure').disabled = false;
  status('Введите собственный зарегистрированный Cast App ID.');
};
byId('configure').onclick = () => {
  const id = byId('appId').value.trim().toUpperCase();
  if (!/^[0-9A-F]{8}$/.test(id)) { status('Некорректный Cast App ID.'); return; }
  try {
    context = cast.framework.CastContext.getInstance();
    context.setOptions({receiverApplicationId:id, androidReceiverCompatible:true, autoJoinPolicy:chrome.cast.AutoJoinPolicy.ORIGIN_SCOPED});
    context.addEventListener(cast.framework.CastContextEventType.SESSION_STATE_CHANGED, refresh);
    byId('configure').disabled = true; byId('appId').disabled = true; refresh();
  } catch (e) { status('Ошибка настройки Cast: '+String(e)); }
};
byId('load').onclick = async () => {
  try {
    const raw = byId('url').value.trim(); const url = new URL(raw);
    if (url.protocol !== 'https:' || url.username || url.password || url.hash || url.port || raw.length > 8192) throw new Error('Нужна прямая HTTPS-ссылка без логина и пароля.');
    const session = context?.getCurrentSession(); if (!session) throw new Error('Нет Cast-сессии.');
    const media = new chrome.cast.media.MediaInfo(raw, byId('mime').value);
    const request = new chrome.cast.media.LoadRequest(media); request.autoplay = true;
    await session.loadMedia(request); status('Запрос принят. Проверьте воспроизведение на телевизоре.');
  } catch (e) { status('Ошибка отправки: '+String(e)); }
};
byId('end').onclick = () => { context?.endCurrentSession(true); refresh(); };
