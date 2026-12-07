const room = document.getElementById("chat-room");
const view = document.getElementById("room-view");
const composer = document.getElementById("composer");
const menuButton = document.getElementById("room-menu");
const panel = document.getElementById("chat-panel");
const panelTitle = document.getElementById("chat-panel-title");
const panelBody = document.getElementById("chat-panel-body");
const panelMenu = document.getElementById("chat-panel-menu");
const panelError = document.getElementById("chat-panel-error");
const panelTitles = {menu: "채팅방 메뉴", topic: "현재 질문", people: "참여자", question: "보조 질문", end: "조기 종료"};
let activePanel;
let lastPanelContent;
let panelTrigger;
let storyStep;

const error = document.getElementById("chat-error");
const connection = document.getElementById("chat-connection");
const input = composer.elements.message;
let busy = false;
let pending = false;
let lastFragment = "";
let poll;
let sessionRefresh;
let socket;
let reconnectTimer;
let connectTimeout;
let heartbeat;
let lastPong;
let refreshTimer;
let countdownDeadline;
let countdownTimer;
let transportStopped = false;
let refreshAgain = false;
let retryAfter = 0;
let reconnectDelay = 1000;

function queueRefresh() {
    if (transportStopped || refreshTimer) return;
    refreshTimer = setTimeout(() => {
        refreshTimer = undefined;
        refresh(true);
    }, Math.max(1000, retryAfter - Date.now()));
}

function updateCountdown() {
    const label = document.getElementById("room-countdown");
    if (!label || countdownDeadline === undefined) return;
    const seconds = Math.max(0, Math.ceil((countdownDeadline - Date.now()) / 1000));
    const minutes = String(Math.floor(seconds / 60)).padStart(2, "0");
    label.textContent = `${minutes}:${String(seconds % 60).padStart(2, "0")}`;
    document.getElementById("room-ending-soon").hidden = seconds > 300;
}

function resetCountdown() {
    const label = document.getElementById("room-countdown");
    if (label) countdownDeadline = Date.now() + Number(label.dataset.seconds) * 1000;
    updateCountdown();
}

function stopTransport() {
    transportStopped = true;
    clearInterval(poll);
    clearInterval(countdownTimer);
    clearInterval(sessionRefresh);
    clearInterval(heartbeat);
    clearTimeout(reconnectTimer);
    clearTimeout(connectTimeout);
    clearTimeout(refreshTimer);
    socket?.close();
}

function connectUpdates() {
    if (transportStopped || !window.WebSocket || socket) return;
    const url = new URL(room.dataset.api + "socket", location.href);
    url.protocol = location.protocol === "https:" ? "wss:" : "ws:";
    socket = new WebSocket(url);
    connectTimeout = setTimeout(() => socket?.close(), 5000);
    socket.addEventListener("open", () => {
        clearTimeout(connectTimeout);
        clearInterval(poll);
        poll = undefined;
        sessionRefresh = setInterval(queueRefresh, 300000);
        reconnectDelay = 1000;
        lastPong = Date.now();
        heartbeat = setInterval(() => {
            if (Date.now() - lastPong > 60000) socket.close();
            else if (socket.readyState === WebSocket.OPEN) socket.send("ping");
        }, 25000);
        queueRefresh();
    });
    socket.addEventListener("message", event => {
        if (event.data === "changed") queueRefresh();
        if (event.data === "pong") lastPong = Date.now();
    });
    socket.addEventListener("close", () => {
        clearTimeout(connectTimeout);
        clearInterval(heartbeat);
        clearInterval(sessionRefresh);
        socket = undefined;
        if (transportStopped) return;
        if (!poll) poll = setInterval(() => refresh(), 4000);
        queueRefresh();
        reconnectTimer = setTimeout(connectUpdates, reconnectDelay);
        reconnectDelay = Math.min(reconnectDelay * 2, 30000);
    });
}
let pendingMessage;

const viewport = window.visualViewport;

// 모바일 키보드가 열리면 실제로 보이는 화면 높이에 맞춰 채팅과 입력창을 배치한다.
function fitChatToViewport() {
    if (!viewport || Math.abs(viewport.scale - 1) >= .01) return;
    const messages = document.getElementById("messages");
    const atBottom = messages && messages.scrollHeight - messages.scrollTop - messages.clientHeight < 36;
    room.style.setProperty("--chat-visible-height", `${Math.floor(viewport.height)}px`);
    room.style.setProperty("--chat-visible-top", `${Math.max(0, viewport.offsetTop)}px`);
    if (atBottom) messages.scrollTop = messages.scrollHeight;
}

viewport?.addEventListener("resize", fitChatToViewport);
viewport?.addEventListener("scroll", fitChatToViewport);
window.addEventListener("resize", fitChatToViewport);
window.addEventListener("pageshow", fitChatToViewport);
fitChatToViewport();

// 서버가 이미 공개한 단계 사이를 이동한다. 새 단계 공개는 서버의 투표 결과를 따른다.
function renderStory(move = 0) {
    const story = panelBody.querySelector("[data-story]");
    if (!story) return;
    const steps = [...story.querySelectorAll("[data-story-step]")];
    const last = steps.length - 1;
    const saved = steps.findIndex(step => Number(step.dataset.storyStep) === storyStep);
    const current = saved < 0 ? last : saved;
    if (move > 0 && current === last && storyStep < 4) {
        openPanel("question");
        return;
    }
    const index = Math.min(last, Math.max(0, current + move));
    storyStep = Number(steps[index].dataset.storyStep);
    steps.forEach((step, position) => { step.hidden = index !== position; });
    const progress = story.querySelector(".story-progress");
    progress.setAttribute("aria-valuenow", storyStep);
    [...progress.children].forEach((mark, position) => {
        mark.classList.toggle("is-filled", position < storyStep);
    });
    story.querySelector('[data-story-move="-1"]').disabled = index === 0;
    const next = story.querySelector('[data-story-move="1"]');
    next.disabled = index === last && storyStep === 4;
    next.textContent = index === last && storyStep < 4 ? "다음 이야기 요청" : "다음 이야기";
}

function syncPanel() {
    const state = document.getElementById("room-state");
    menuButton.textContent = state?.dataset.votes === "true" ? "메뉴 · 동의 요청" : "메뉴";
    if (!activePanel || activePanel === "menu") return;
    const template = state?.querySelector(`template[data-content="${activePanel}"]`);
    if (template && template.innerHTML !== lastPanelContent) {
        panelBody.replaceChildren(template.content.cloneNode(true));
        lastPanelContent = template.innerHTML;
        if (activePanel === "topic") renderStory();
    }
}

function openPanel(name, trigger) {
    if (!Object.hasOwn(panelTitles, name)) return;
    if (!panel.open) panelTrigger = trigger;
    activePanel = name;
    if (name === "topic") storyStep = undefined;
    lastPanelContent = undefined;
    panelTitle.textContent = panelTitles[name];
    panelMenu.hidden = name !== "menu";
    panelBody.hidden = name === "menu";
    panelBody.replaceChildren();
    showError("");
    syncPanel();
    if (!panel.open) panel.showModal();
    panel.querySelector("form[method=dialog] button")?.focus();
}

panel.addEventListener("close", () => {
    activePanel = undefined;
    if (panelTrigger?.isConnected) {
        panelTrigger.focus();
    } else {
        (view.querySelector("[data-panel=topic]") ?? menuButton).focus();
    }
});

function showError(message) {
    error.textContent = panel.open ? "" : message;
    error.hidden = !error.textContent;
    panelError.textContent = panel.open ? message : "";
    panelError.hidden = !panelError.textContent;
}

function showConnection(message) {
    if (connection.textContent !== message) connection.textContent = message;
    connection.hidden = !message;
}

// 소켓 알림과 재연결 시 기존 권한 검사를 거치는 화면 조각을 가져온다.
async function refresh(force = false) {
    if (transportStopped) return;
    if (Date.now() < retryAfter) {
        if (force) queueRefresh();
        return;
    }
    if (pending || (busy && !force)) {
        refreshAgain ||= force;
        return;
    }
    pending = true;
    try {
        const response = await fetch(room.dataset.api + "view", {signal: AbortSignal.timeout(5000)});
        if (response.status === 401) {
            location.assign(room.dataset.login);
            return;
        }
        if (response.status === 404) {
            location.assign(room.dataset.match);
            return;
        }
        if (response.status === 429) {
            retryAfter = Date.now() + (Number(response.headers.get("Retry-After")) || 60) * 1000;
            queueRefresh();
            return;
        }
        if (!response.ok) throw new Error();
        const html = await response.text();
        showConnection("");
        if (html === lastFragment) return;
        const replacement = new DOMParser().parseFromString(html, "text/html").getElementById("room-state");
        if (!replacement) throw new Error();
        const previous = document.getElementById("messages");
        const oldTop = previous?.scrollTop ?? 0;
        const atBottom = !previous || previous.scrollHeight - oldTop - previous.clientHeight < 36;
        const previousStep = document.getElementById("room-state")?.dataset.step;
        view.replaceChildren(replacement);
        resetCountdown();
        syncPanel();
        if (panel.open && activePanel === "question" && previousStep !== replacement.dataset.step
                && replacement.dataset.ended !== "true") {
            openPanel("topic");
        }
        lastFragment = html;
        const messages = document.getElementById("messages");
        if (messages) messages.scrollTop = atBottom ? messages.scrollHeight : oldTop;
        if (replacement.dataset.ended === "true") {
            composer.hidden = true;
            menuButton.hidden = true;
            if (panel.open) panel.close();
            stopTransport();
        }
    } catch {
        showConnection("연결이 끊겼어요. 대화 상태를 다시 확인하고 있어요.");
        queueRefresh();
    } finally {
        pending = false;
        if (refreshAgain) {
            refreshAgain = false;
            queueRefresh();
        }
    }
}

async function submit(action, data) {
    if (busy) return;
    busy = true;
    showError("");
    try {
        const response = await fetch(room.dataset.api + action, {
            method: "POST",
            signal: AbortSignal.timeout(12000),
            body: new URLSearchParams({
                token: room.dataset.token,
                revision: document.getElementById("room-state")?.dataset.revision ?? "",
                ...data
            })
        });
        if (response.status === 401) {
            location.assign(room.dataset.login);
            return;
        }
        if (response.status === 409) {
            if (action === "send") {
                pendingMessage = undefined;
                showError("채팅방 상태가 바뀌었어요. 메시지를 확인하고 다시 시도해 주세요.");
            }
            await refresh(true);
            return;
        }
        if (response.status === 422) {
            showError("부적절한 표현이나 연락처가 포함된 메시지는 보낼 수 없어요.");
            return;
        }
        if (response.status === 503) {
            showError("지금은 메시지를 검사할 수 없어요. 잠시 후 다시 시도해 주세요.");
            return;
        }
        if (!response.ok) {
            showError(response.status === 429 ? "잠시 기다렸다가 다시 시도해 주세요."
                : "요청을 처리할 수 없어요. 다시 시도해 주세요.");
            return;
        }
        if (action === "send") {
            pendingMessage = undefined;
            if (input.value.trim() === data.message) input.value = "";
        }
        await refresh(true);
    } catch {
        showError(action === "send" ? "전송을 확인하지 못했어요. 입력한 메시지를 다시 보낼 수 있어요."
            : "연결을 확인하고 다시 시도해 주세요.");
    } finally {
        busy = false;
    }
}

composer.addEventListener("submit", event => {
    event.preventDefault();
    const message = input.value.trim();
    if (!message || busy) return;
    const roomKey = document.getElementById("room-state")?.dataset.roomKey;
    if (!roomKey) return;
    if (pendingMessage?.message !== message || pendingMessage.roomKey !== roomKey) {
        pendingMessage = {message, roomKey, requestId: crypto.randomUUID()};
    }
    submit("send", pendingMessage);
});
room.addEventListener("click", event => {
    const step = event.target.closest("button[data-story-move]");
    if (step) renderStory(Number(step.dataset.storyMove));
    const trigger = event.target.closest("button[data-panel]");
    if (trigger) openPanel(trigger.dataset.panel, trigger);
    const button = event.target.closest("button[data-action]");
    if (button) submit(button.dataset.action, {agree: button.dataset.agree});
});
syncPanel();
if (!composer.hidden) {
    const messages = document.getElementById("messages");
    if (messages) messages.scrollTop = messages.scrollHeight;
    resetCountdown();
    countdownTimer = setInterval(updateCountdown, 1000);
    poll = setInterval(() => refresh(), 4000);
    connectUpdates();
    window.addEventListener("pageshow", event => {
        if (event.persisted) queueRefresh();
    });
    document.addEventListener("visibilitychange", () => {
        if (document.visibilityState === "visible") queueRefresh();
    });
}
