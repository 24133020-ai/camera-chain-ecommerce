(() => {
    const context = document.querySelector('meta[name="ctx"]')?.content || '/';
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const bell = document.querySelector('#notification-bell');
    const unread = document.querySelector('#notification-count');
    const notifications = document.querySelector('#notification-list');
    const panel = document.querySelector('#camera-chat');
    const inboxUrl = context + 'api/user/notifications';
    const formatTime = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'short' });

    async function request(url, options = {}) {
        const headers = { Accept: 'application/json', ...options.headers };
        if (options.method === 'POST' && csrfHeader) headers[csrfHeader] = csrfToken;
        const response = await fetch(url, { ...options, headers });
        if (!response.ok) {
            const error = await response.json().catch(() => ({}));
            throw new Error(error.error || 'Không thực hiện được yêu cầu.');
        }
        return response.status === 204 ? null : response.json();
    }

    async function refreshInbox() {
        if (!notifications) return;
        try {
            const inbox = await request(inboxUrl);
            unread.hidden = inbox.unread === 0;
            unread.textContent = inbox.unread;
            notifications.replaceChildren();
            if (!inbox.items.length) {
                const empty = document.createElement('p');
                empty.className = 'text-muted small p-2 m-0';
                empty.textContent = 'Chưa có thông báo.';
                notifications.append(empty);
            }
            for (const item of inbox.items) {
                const link = document.createElement('a');
                link.className = 'list-group-item list-group-item-action' + (item.read ? '' : ' fw-semibold');
                link.href = context + (item.link || '').replace(/^\/+/, '');
                link.textContent = item.content;
                notifications.append(link);
            }
        } catch {
            notifications.textContent = 'Chưa tải được thông báo.';
        }
    }

    function showNotification(item) {
        refreshInbox();
        const area = document.querySelector('#notification-toast-area');
        if (!area || !window.bootstrap) return;
        const toast = document.createElement('div');
        toast.className = 'toast';
        const body = document.createElement('div');
        body.className = 'toast-body';
        body.textContent = item.title + ' · ' + item.content;
        toast.append(body);
        area.append(toast);
        toast.addEventListener('hidden.bs.toast', () => toast.remove(), { once: true });
        window.bootstrap.Toast.getOrCreateInstance(toast, { delay: 4500 }).show();
    }

    bell?.addEventListener('click', refreshInbox);
    document.querySelector('#notification-read')?.addEventListener('click', async event => {
        event.stopPropagation();
        try {
            await request(inboxUrl + '/read', { method: 'POST' });
            await refreshInbox();
        } catch (error) {
            notifications.textContent = error.message;
        }
    });

    const storeId = Number(panel?.dataset.store);
    const buyerId = panel?.dataset.buyer ? Number(panel.dataset.buyer) : null;
    const viewerId = Number(panel?.dataset.viewer);
    const expectedBuyer = buyerId || viewerId;
    const status = document.querySelector('#chat-status');
    const list = document.querySelector('#chat-messages');
    const content = document.querySelector('#chat-content');
    const messageIds = new Set();
    const query = buyerId ? '?buyerId=' + buyerId : '';
    const chatPath = context + 'api/user/chat/' + storeId;

    function showMessage(message) {
        if (!list || message.storeId !== storeId || message.buyerId !== expectedBuyer || messageIds.has(message.id)) return;
        messageIds.add(message.id);
        const entry = document.createElement('div');
        entry.className = 'mb-2 rounded p-2 ' + (message.senderId === viewerId ? 'bg-light text-end' : 'border');
        entry.dataset.id = message.id;
        const summary = document.createElement('div');
        summary.className = 'small text-muted';
        summary.textContent = message.senderName + ' · ' + formatTime.format(new Date(message.sentAt));
        const text = document.createElement('div');
        text.className = 'text-break';
        text.textContent = message.content;
        entry.append(summary, text);
        const next = Array.from(list.children).find(child => Number(child.dataset.id) > message.id);
        list.insertBefore(entry, next || null);
        list.scrollTop = list.scrollHeight;
    }

    function markRead() {
        if (panel && document.visibilityState === 'visible') {
            request(chatPath + '/read' + query, { method: 'POST' }).catch(() => {});
        }
    }

    async function loadChat() {
        if (!panel) return;
        try {
            const messages = await request(chatPath + query);
            messages.forEach(showMessage);
            markRead();
        } catch (error) {
            status.textContent = error.message;
        }
    }

    let client;
    if (window.StompJs?.Client && window.SockJS) {
        client = new window.StompJs.Client({
            webSocketFactory: () => new window.SockJS(context + 'ws', null, { transports: ['websocket'] }),
            reconnectDelay: 4000,
            onConnect: () => {
                client.subscribe('/user/queue/notify', frame => showNotification(JSON.parse(frame.body)));
                client.subscribe('/user/queue/chat', frame => {
                    const message = JSON.parse(frame.body);
                    showMessage(message);
                    if (message.storeId === storeId && message.buyerId === expectedBuyer) markRead();
                });
                client.subscribe('/user/queue/chat-errors', frame => {
                    if (status) status.textContent = JSON.parse(frame.body).error;
                });
                refreshInbox();
                loadChat();
            }
        });
        client.activate();
    }

    document.addEventListener('visibilitychange', markRead);
    document.querySelector('#chat-form')?.addEventListener('submit', async event => {
        event.preventDefault();
        const draft = content.value.trim();
        if (!draft) return;
        const button = event.currentTarget.querySelector('button[type="submit"]');
        button.disabled = true;
        status.textContent = '';
        try {
            const message = await request(chatPath, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ buyerId, content: draft })
            });
            showMessage(message);
            if (content.value.trim() === draft) content.value = '';
        } catch (error) {
            status.textContent = error.message;
        } finally {
            button.disabled = false;
        }
    });
    refreshInbox();
    loadChat();
})();
