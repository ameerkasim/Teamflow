/* eslint-disable no-undef */
importScripts('https://www.gstatic.com/firebasejs/11.4.0/firebase-app-compat.js');
importScripts('https://www.gstatic.com/firebasejs/11.4.0/firebase-messaging-compat.js');

(function initIssacTtmMessagingSw() {
  const swUrl = new URL(self.location.href);
  const params = swUrl.searchParams;

  const cfg = {
    apiKey: params.get('apiKey') || 'AIzaSyBjyDgFs99XtAVD67mn_Z4Dono2YbA7EEo',
    authDomain: params.get('authDomain') || 'gen-lang-client-0654512471.firebaseapp.com',
    projectId: params.get('projectId') || 'gen-lang-client-0654512471',
    storageBucket: params.get('storageBucket') || 'gen-lang-client-0654512471.firebasestorage.app',
    messagingSenderId: params.get('messagingSenderId') || '5058714211',
    appId: params.get('appId') || '',
  };

  function buildTargetUrl(data) {
    const query = new URLSearchParams();
    const teamId = String((data && (data.teamId || data.workspaceId)) || '').trim();
    const taskId = String((data && (data.taskId || data.targetId)) || '').trim();
    const type = String((data && (data.type || data.notificationType)) || '').trim();
    const targetType = String((data && data.targetType) || '').trim();
    const notificationId = String((data && data.notificationId) || '').trim();
    if (teamId) query.set('notifTeamId', teamId);
    if (taskId) query.set('notifTaskId', taskId);
    if (type) query.set('notifType', type);
    if (targetType) query.set('notifTargetType', targetType);
    if (notificationId) query.set('notifId', notificationId);
    const qs = query.toString();
    return qs ? `${self.location.origin}/?${qs}` : `${self.location.origin}/`;
  }

  async function hasFocusedWindowClient() {
    const list = await self.clients.matchAll({
      type: 'window',
      includeUncontrolled: true,
    });
    return list.some((c) => c.visibilityState === 'visible' && c.focused);
  }

  if (cfg.appId && typeof firebase !== 'undefined') {
    try {
      if (!firebase.apps.length) {
        firebase.initializeApp(cfg);
      }
      const messaging = firebase.messaging();
      messaging.onBackgroundMessage(async (payload) => {
        if (await hasFocusedWindowClient()) {
          return;
        }
        const data = payload?.data || {};
        const notif = payload?.notification || {};
        const title = notif.title || data.title || 'ISSAC TEAM TASK MANAGEMENT';
        const rawBody = notif.body || data.body || 'You have a new workspace notification.';
        const rawActor = String(data.actorName || '').trim();
        const body =
          rawActor &&
          !rawActor.toUpperCase().includes('ISSAC') &&
          !rawBody.toLowerCase().startsWith(`from ${rawActor.toLowerCase()}:`)
            ? `From ${rawActor}: ${rawBody}`
            : rawBody;
        const notificationId = String(data.notificationId || Date.now());
        const targetUrl = data.link || buildTargetUrl(data);

        await self.registration.showNotification(title, {
          body,
          icon: notif.icon || '/assets/issac-ttm-logo-192.png',
          badge: '/assets/issac-ttm-favicon.png',
          tag: `teamflow_${notificationId}`,
          renotify: true,
          data: {
            url: targetUrl,
            teamId: data.teamId || data.workspaceId || '',
            taskId: data.taskId || data.targetId || '',
            type: data.type || data.notificationType || '',
            targetType: data.targetType || '',
            notificationId: data.notificationId || '',
            actorName: rawActor,
          },
        });
      });
    } catch {
      // Service worker messaging fallback stays active if Firebase config is incomplete
    }
  }

  self.addEventListener('notificationclick', (event) => {
    event.notification.close();
    const data = (event.notification && event.notification.data) || {};
    const targetUrl = data.url || buildTargetUrl(data);

    event.waitUntil(
      self.clients
        .matchAll({ type: 'window', includeUncontrolled: true })
        .then(async (clientList) => {
          for (const client of clientList) {
            if (client.url && client.url.startsWith(self.location.origin)) {
              if ('focus' in client) {
                await client.focus();
              }
              client.postMessage({
                type: 'ISSAC_TTM_NOTIFICATION_CLICK',
                payload: data,
              });
              return;
            }
          }
          if (self.clients.openWindow) {
            return self.clients.openWindow(targetUrl);
          }
          return undefined;
        })
    );
  });
})();
