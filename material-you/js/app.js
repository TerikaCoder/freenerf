import { SEEDS, normalizeHex, applyScheme } from "./theme.js";

/* ==========================================================================
   Freenerf — Material You shell behaviour
   Screens, offline chat preview, Android-inspired settings and Theme Studio.
   No agent tools or user credentials are connected to this static frontend.
   ========================================================================== */

const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

const escapeHtml = (value = "") =>
  String(value).replace(/[&<>"']/g, (character) => ({
    "&": "&amp;",
    "<": "&lt;",
    ">": "&gt;",
    '"': "&quot;",
    "'": "&#39;",
  })[character]);

const richText = (value = "") =>
  escapeHtml(value)
    .replace(/`([^`]+)`/g, "<code>$1</code>")
    .replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");

/* ---- Persisted theme ---------------------------------------------------- */
const STORE_KEY = "freenerf.material-you.theme";
const THEME_DEFAULTS = {
  mode: "system",
  seed: "verdant",
  custom: "",
  contrast: "standard",
  amoled: false,
};

function loadTheme() {
  try {
    const raw = JSON.parse(localStorage.getItem(STORE_KEY) || "{}");
    return {
      mode: ["system", "light", "dark"].includes(raw.mode) ? raw.mode : THEME_DEFAULTS.mode,
      seed: SEEDS[raw.seed] ? raw.seed : THEME_DEFAULTS.seed,
      custom: normalizeHex(raw.custom) || "",
      contrast: ["standard", "medium", "high"].includes(raw.contrast)
        ? raw.contrast
        : THEME_DEFAULTS.contrast,
      amoled: Boolean(raw.amoled),
    };
  } catch {
    return { ...THEME_DEFAULTS };
  }
}

function saveTheme() {
  try {
    localStorage.setItem(STORE_KEY, JSON.stringify(theme));
  } catch {
    /* Storage can be unavailable in private windows; the theme still applies. */
  }
}

let theme = loadTheme();
let effectiveDark = false;

const sessions = [];

const state = {
  screen: "home",
  filter: "all",
  query: "",
  settingsCategory: null,
  preferences: {
    provider: "openrouter",
    model: "openai/gpt-4o-mini",
    temperature: 0.2,
    maxTokens: 4096,
    maxSteps: 25,
    customPrompt: "",
    baseUrl: "",
    permission: "normal",
    sshHost: "",
    sshPort: "22",
    sshUser: "",
    sshDirectory: "",
    streaming: true,
  },
};

let activeId = null;

/* ---- Element references ------------------------------------------------- */
const chatTitle = $("#chat-title");
const chatSub = $("#chat-sub-text");
const chatBar = $("#chat-bar");
const chatScroll = $("#chat-scroll");
const thread = $("#chat-thread");
const promptEl = $("#prompt");
const sendBtn = $("#send-btn");
const chatMenuBtn = $("#chat-menu-btn");

const sessionsBar = $("#sessions-bar");
const sessionsScroll = $("#sessions-scroll");
const sessionList = $("#session-list");
const sessionsCount = $("#sessions-count");
const sessionsEmpty = $("#sessions-empty");
const searchToggle = $("#search-toggle");
const sessionsSearch = $("#sessions-search");
const sessionSearch = $("#session-search");
const newSessionBtn = $("#new-session");

const railTheme = $("#rail-theme");
const amoledSwitch = $("#amoled-switch");
const customHex = $("#custom-hex");
const applyHexBtn = $("#apply-hex");
const accentStatus = $("#accent-status");
const settingsTitle = $("#settings-title");
const settingsSummary = $("#settings-summary");
const settingsBack = $("#settings-back");
const settingsHome = $("#settings-home");
const sessionMenu = $("#session-menu");
const renameDialog = $("#rename-dialog");
const renameForm = $("#rename-form");
const renameInput = $("#rename-input");
const snackbar = $("#snackbar");

let renameTarget = null;
let snackbarTimer = 0;

const activeSession = () => sessions.find((session) => session.id === activeId) || null;

/* ---- Chat rendering ----------------------------------------------------- */
const EMPTY_MARKUP = `
  <div class="empty-chat">
    <div class="empty-chat__hero" aria-hidden="true"><span class="ms">cloud_off</span></div>
    <h2 class="md-headline-small">No agent is connected</h2>
    <p class="md-body-medium">This browser has no project workspace or AI runtime. You can try a message, but it will not be sent to a model or change any files.</p>
    <div class="suggestions">
      <button class="suggestion" type="button" data-go="settings">
        <span class="ms" aria-hidden="true">lan</span>
        <span class="suggestion__label">How to connect a remote agent</span>
        <span class="ms suggestion__arrow" aria-hidden="true">arrow_forward</span>
      </button>
      <button class="suggestion" type="button" data-external="https://github.com/IAmTerika/freenerf">
        <span class="ms" aria-hidden="true">code</span>
        <span class="suggestion__label">Explore the FreeNerf repository</span>
        <span class="ms suggestion__arrow" aria-hidden="true">arrow_forward</span>
      </button>
    </div>
  </div>`;

function renderMessage(message) {
  if (message.type === "prompt") {
    const block = document.createElement("div");
    block.className = "prompt-block";
    block.innerHTML = `<span class="prompt-block__label">PROMPT</span><p>${richText(message.text)}</p>`;
    return block;
  }

  if (message.type === "agent") {
    const text = document.createElement("div");
    text.className = "agent-text";
    text.innerHTML = richText(message.text);
    return text;
  }

  if (message.type === "code") {
    const pre = document.createElement("pre");
    pre.className = "code-block";
    const code = document.createElement("code");
    code.textContent = message.code;
    pre.append(code);
    return pre;
  }

  if (message.type === "status") {
    const pill = document.createElement("div");
    pill.className = "status-pill";
    if (message.tone === "done") pill.classList.add("status-pill--done");
    if (message.tone === "error") pill.classList.add("status-pill--error");
    const marker =
      message.tone === "running"
        ? '<span class="spinner" aria-hidden="true"></span>'
        : `<span class="ms" aria-hidden="true">${
            message.tone === "done" ? "check" : message.tone === "error" ? "error" : "sync"
          }</span>`;
    pill.innerHTML = `${marker}<span>${escapeHtml(message.text)}</span>`;
    return pill;
  }

  if (message.type === "notice") {
    const notice = document.createElement("div");
    notice.className = "connection-notice";
    notice.setAttribute("role", "status");
    notice.textContent = message.text;
    return notice;
  }

  if (message.type === "tool") return renderTool(message);
  return document.createElement("div");
}

function renderTool(message) {
  const card = document.createElement("article");
  card.className = `tool-card tool-card--${message.status}`;

  const head = document.createElement("button");
  head.type = "button";
  head.className = "tool-card__head";
  const expanded = message.status === "waiting";
  head.setAttribute("aria-expanded", String(expanded));

  const tile =
    message.status === "running"
      ? '<span class="spinner" aria-hidden="true"></span>'
      : `<span class="ms" aria-hidden="true">${
          message.status === "done"
            ? "check"
            : message.status === "failed"
              ? "error"
              : message.status === "waiting"
                ? "schedule"
                : "sync"
        }</span>`;

  head.innerHTML = `
    <span class="tool-card__tile">${tile}</span>
    <span class="tool-card__name">${escapeHtml(message.name)}</span>
    <span class="tool-card__time">${escapeHtml(message.duration || "")}</span>
    <span class="ms tool-card__chevron" aria-hidden="true">expand_more</span>`;

  const body = document.createElement("div");
  body.className = "tool-card__body";
  body.hidden = !expanded;
  body.innerHTML = `
    <p class="tool-card__summary">${richText(message.summary || "")}</p>
    ${message.detail ? `<pre class="tool-card__detail">${escapeHtml(message.detail)}</pre>` : ""}`;

  head.addEventListener("click", () => {
    const open = head.getAttribute("aria-expanded") === "true";
    head.setAttribute("aria-expanded", String(!open));
    body.hidden = open;
  });

  card.append(head, body);
  return card;
}

function renderThread() {
  const session = activeSession();
  thread.innerHTML = "";

  if (!session || session.messages.length === 0) {
    thread.classList.add("is-empty");
    thread.innerHTML = EMPTY_MARKUP;
    return;
  }

  thread.classList.remove("is-empty");
  session.messages.forEach((message) => thread.append(renderMessage(message)));
  chatScroll.scrollTop = chatScroll.scrollHeight;
}

function updateChatHeader() {
  const session = activeSession();
  chatTitle.textContent = session ? session.title : "New chat";
  chatSub.textContent = session
    ? `${session.activity || "Offline preview"} · no agent connected`
    : "Agent not connected · browser preview";
}

/* ---- Sessions ----------------------------------------------------------- */
function renderSessions() {
  const query = state.query.trim().toLowerCase();
  const filtered = sessions.filter((session) => {
    const statusMatches = state.filter === "all" || session.status === state.filter;
    const queryMatches = !query || session.title.toLowerCase().includes(query);
    return statusMatches && queryMatches;
  });

  sessionList.innerHTML = "";

  filtered.forEach((session) => {
    const card = document.createElement("div");
    card.className = "session-card";

    const main = document.createElement("button");
    main.type = "button";
    main.className = "session-card__main";
    main.setAttribute("aria-label", `Open session: ${session.title}`);
    main.innerHTML = `
      <span class="session-card__tile"><span class="ms" aria-hidden="true">forum</span></span>
      <span class="session-card__text">
        <span class="session-card__title">${escapeHtml(session.title)}</span>
        <span class="session-card__sub${session.status === "closed" ? " is-closed" : ""}">
          ${session.status === "closed" ? "Closed · " : ""}${escapeHtml(session.time)}${
            session.id === activeId ? " · Active" : ""
          }
        </span>
      </span>`;
    main.addEventListener("click", () => openSession(session.id));

    const more = document.createElement("button");
    more.type = "button";
    more.className = "md-icon-btn session-card__more";
    more.setAttribute("aria-label", `Actions for ${session.title}`);
    more.setAttribute("aria-haspopup", "menu");
    more.innerHTML = '<span class="ms" aria-hidden="true">more_vert</span>';
    more.addEventListener("click", () => openSessionMenu(more, session));

    card.append(main, more);
    sessionList.append(card);
  });

  sessionsEmpty.hidden = filtered.length > 0;
  sessionsEmpty.textContent =
    sessions.length === 0
      ? "No saved sessions. The web preview keeps conversations only until you leave the page."
      : "No sessions match this filter.";

  sessionsCount.textContent =
    state.filter === "all" && !query
      ? `${sessions.length} session${sessions.length === 1 ? "" : "s"}`
      : `${filtered.length} of ${sessions.length} sessions`;
}

function openSession(id) {
  activeId = id;
  updateChatHeader();
  renderSessions();
  go("chat");
}

function newSession() {
  const session = {
    id: `s-${Date.now()}`,
    title: "New session",
    time: "now",
    status: "open",
    activity: "",
    messages: [],
  };
  sessions.unshift(session);
  activeId = session.id;
  updateChatHeader();
  renderSessions();
  go("chat");
  renderThread();
  promptEl.focus();
}

/* ---- Session menu ------------------------------------------------------- */
let menuAnchor = null;

function closeMenu() {
  if (sessionMenu.hidden) return;
  sessionMenu.hidden = true;
  sessionMenu.innerHTML = "";
  if (menuAnchor) menuAnchor.setAttribute("aria-expanded", "false");
  menuAnchor = null;
}

function menuItem(icon, label, options = {}) {
  const button = document.createElement("button");
  button.type = "button";
  button.className = "md-menu__item";
  if (options.danger) button.classList.add("md-menu__item--danger");
  button.setAttribute("role", "menuitem");
  button.innerHTML = `<span class="ms" aria-hidden="true">${icon}</span>${escapeHtml(label)}`;
  button.addEventListener("click", options.onSelect);
  return button;
}

function openSessionMenu(anchor, session) {
  closeMenu();
  menuAnchor = anchor;
  sessionMenu.innerHTML = "";
  sessionMenu.append(
    menuItem("edit", "Rename session", { onSelect: () => openRename(session) }),
    menuItem(
      session.status === "closed" ? "unarchive" : "archive",
      session.status === "closed" ? "Reopen session" : "Close session",
      {
        onSelect: () => {
          session.status = session.status === "closed" ? "open" : "closed";
          closeMenu();
          renderSessions();
          updateChatHeader();
          showSnackbar(
            session.status === "closed"
              ? "Session closed. It stays in history."
              : "Session reopened.",
          );
        },
      },
    ),
  );

  const divider = document.createElement("div");
  divider.className = "md-menu__divider";
  sessionMenu.append(
    divider,
    menuItem("delete", "Delete session", {
      danger: true,
      onSelect: () => {
        closeMenu();
        deleteSession(session);
      },
    }),
  );

  sessionMenu.hidden = false;
  const rect = anchor.getBoundingClientRect();
  const width = sessionMenu.offsetWidth;
  const height = sessionMenu.offsetHeight;
  const left = Math.max(8, Math.min(window.innerWidth - width - 8, rect.right - width));
  let top = rect.bottom + 4;
  if (top + height > window.innerHeight - 8) top = Math.max(8, rect.top - height - 4);
  sessionMenu.style.left = `${left}px`;
  sessionMenu.style.top = `${top}px`;
  menuAnchor = anchor;
  anchor.setAttribute("aria-expanded", "true");

  const first = sessionMenu.querySelector(".md-menu__item");
  if (first) first.focus({ preventScroll: true });
}

function deleteSession(session) {
  const index = sessions.indexOf(session);
  if (index < 0) return;
  sessions.splice(index, 1);
  if (activeId === session.id) {
    activeId = sessions[0]?.id ?? null;
    updateChatHeader();
    renderThread();
  }
  renderSessions();
  showSnackbar("Session deleted", "Undo", () => {
    sessions.splice(Math.min(index, sessions.length), 0, session);
    renderSessions();
  });
}

/* ---- Rename dialog ------------------------------------------------------ */
function openRename(session) {
  closeMenu();
  renameTarget = session;
  renameInput.value = session.title;
  renameDialog.returnValue = "";
  renameDialog.showModal();
  renameInput.focus();
  renameInput.select();
}

renameForm.addEventListener("submit", (event) => {
  renameDialog.returnValue = event.submitter?.value || "save";
});

renameDialog.addEventListener("close", () => {
  if (renameDialog.returnValue !== "save" || !renameTarget) {
    renameTarget = null;
    return;
  }
  const title = renameInput.value.trim();
  if (title) {
    renameTarget.title = title;
    if (renameTarget.id === activeId) updateChatHeader();
    renderSessions();
    showSnackbar("Session renamed");
  }
  renameTarget = null;
});

/* ---- Theme Studio ------------------------------------------------------- */
const seedLabel = (seed) => seed.charAt(0).toUpperCase() + seed.slice(1);

function syncThemeControls() {
  $$("[data-mode]").forEach((button) =>
    button.setAttribute("aria-pressed", String(theme.mode === button.dataset.mode)),
  );
  $$("[data-contrast]").forEach((button) =>
    button.setAttribute("aria-pressed", String(theme.contrast === button.dataset.contrast)),
  );
  amoledSwitch.checked = theme.amoled;

  $$(".accent-swatch").forEach((swatch) => {
    const selected = !theme.custom && theme.seed === swatch.dataset.seed;
    swatch.setAttribute("aria-pressed", String(selected));
  });

  customHex.value = theme.custom || "";
  customHex.removeAttribute("aria-invalid");
  accentStatus.classList.remove("is-error");
  accentStatus.textContent = theme.custom
    ? `Custom seed ${theme.custom} · ${effectiveDark ? "dark" : "light"} palette across every role.`
    : `${seedLabel(theme.seed)} seed · ${effectiveDark ? "dark" : "light"} palette · ${theme.contrast} contrast.`;

  railTheme.innerHTML = `<span class="ms" aria-hidden="true">${effectiveDark ? "light_mode" : "dark_mode"}</span>`;
  railTheme.setAttribute("aria-label", effectiveDark ? "Switch to light theme" : "Switch to dark theme");
}

function applyTheme() {
  effectiveDark = applyScheme(theme).dark;
  syncThemeControls();
}

function setTheme(patch, announce) {
  theme = { ...theme, ...patch };
  saveTheme();
  applyTheme();
  if (announce) showSnackbar(announce);
}

$$("[data-mode]").forEach((button) => {
  button.addEventListener("click", () => setTheme({ mode: button.dataset.mode }));
});

$$("[data-contrast]").forEach((button) => {
  button.addEventListener("click", () =>
    setTheme({ contrast: button.dataset.contrast }, `${button.dataset.contrast} contrast`),
  );
});

$$(".accent-swatch").forEach((swatch) => {
  swatch.addEventListener("click", () => {
    setTheme({ seed: swatch.dataset.seed, custom: "" }, `${swatch.getAttribute("aria-label")} accent`);
  });
});

amoledSwitch.addEventListener("change", () => setTheme({ amoled: amoledSwitch.checked }));

function applyCustomAccent() {
  const value = normalizeHex(customHex.value);
  if (!value) {
    accentStatus.textContent = "Enter a six-digit hex colour, for example #4F6B52.";
    accentStatus.classList.add("is-error");
    customHex.setAttribute("aria-invalid", "true");
    customHex.focus();
    return;
  }
  customHex.removeAttribute("aria-invalid");
  setTheme({ custom: value }, `Accent set to ${value}`);
}

applyHexBtn.addEventListener("click", applyCustomAccent);
customHex.addEventListener("keydown", (event) => {
  if (event.key === "Enter") {
    event.preventDefault();
    applyCustomAccent();
  }
});

railTheme.addEventListener("click", () => {
  setTheme({ mode: effectiveDark ? "light" : "dark" });
});

const systemTheme = window.matchMedia("(prefers-color-scheme: dark)");
const onSystemTheme = () => {
  if (theme.mode === "system") applyTheme();
};
if (systemTheme.addEventListener) systemTheme.addEventListener("change", onSystemTheme);
else systemTheme.addListener(onSystemTheme);

/* ---- Navigation --------------------------------------------------------- */
function go(screen) {
  if (!["home", "chat", "sessions", "settings"].includes(screen)) screen = "home";
  state.screen = screen;

  $$(".screen").forEach((element) => {
    element.hidden = element.id !== `screen-${screen}`;
  });

  $$("[data-screen]").forEach((button) => {
    if (button.dataset.screen === screen) button.setAttribute("aria-current", "page");
    else button.removeAttribute("aria-current");
  });

  if (screen === "sessions") {
    renderSessions();
    sessionsScroll.scrollTop = 0;
    sessionsBar.classList.remove("is-collapsed");
  }
  if (screen === "chat") renderThread();
  if (screen === "settings") showSettingsCategory();

  const current = $(`#screen-${screen}`);
  current.classList.remove("is-entering");
  void current.offsetWidth;
  current.classList.add("is-entering");

  if (location.hash !== `#${screen}`) history.replaceState(null, "", `#${screen}`);
}

$$("[data-screen]").forEach((button) => {
  button.addEventListener("click", () => go(button.dataset.screen));
});

$$("[data-go]").forEach((button) => {
  button.addEventListener("click", () => go(button.dataset.go));
});

/* ---- Settings navigation and private preview drafts ------------------- */
const SETTINGS_CATEGORIES = {
  general: ["General", "Generation, custom instructions, updates"],
  appearance: ["Appearance", "Theme Studio, palette, contrast"],
  providers: ["Providers", "Provider, API endpoint and key status"],
  models: ["Models", "Model selection and catalog"],
  permissions: ["Permissions", "What the agent may do"],
  workspace: ["Workspace", "Folder, storage and imports"],
  ssh: ["SSH", "Remote host and workspace setup"],
  about: ["About", "Version, tools and privacy"],
};

function showSettingsCategory(name = null) {
  if (name && !SETTINGS_CATEGORIES[name]) return;
  state.settingsCategory = name;
  settingsHome.hidden = Boolean(name);
  $$(".settings-panel").forEach((panel) => {
    panel.hidden = panel.dataset.panel !== name;
  });
  settingsBack.hidden = !name;
  settingsTitle.textContent = name ? SETTINGS_CATEGORIES[name][0] : "Settings";
  settingsSummary.textContent = name
    ? SETTINGS_CATEGORIES[name][1]
    : "Make FreeNerf work the way you do";
  $("#settings-scroll").scrollTop = 0;
  if (name === "about") loadAbout();
}

$$("[data-category]").forEach((button) => {
  button.addEventListener("click", () => showSettingsCategory(button.dataset.category));
});

settingsBack.addEventListener("click", () => showSettingsCategory());

const providerSelect = $("#provider-select");
const providerStatus = $("#provider-status");
const providerUrl = $("#provider-url");
const modelInput = $("#model-id");
const temperatureInput = $("#temperature");
const temperatureValue = $("#temperature-value");
const maxTokensInput = $("#max-tokens");
const maxStepsInput = $("#max-steps");
const customPromptInput = $("#custom-prompt");
const permissionSelect = $("#permission-mode");
const permissionDescription = $("#permission-description");
const providerLabels = {
  openrouter: "OpenRouter",
  gemini: "Google Gemini",
  freellmapi: "FreeLLMAPI",
  "openai-compatible": "OpenAI-compatible",
};
const defaultModels = {
  openrouter: "openai/gpt-4o-mini",
  gemini: "gemini-2.5-flash",
  freellmapi: "auto",
  "openai-compatible": "gpt-4o-mini",
};
const permissionDescriptions = {
  denied: "Read-only mode would refuse writes, shell, SSH, and network tools.",
  normal: "Reads run freely. Writes, shell, SSH, and network tools require approval.",
  full: "Full mode would allow tools without asking. Use only in trusted workspaces.",
};

function syncProviderDraft() {
  const provider = state.preferences.provider;
  providerStatus.textContent = `${providerLabels[provider]} selected in this tab. No provider requests are made.`;
  modelInput.value = state.preferences.model;
}

providerSelect.addEventListener("change", () => {
  state.preferences.provider = providerSelect.value;
  state.preferences.model = defaultModels[providerSelect.value];
  syncProviderDraft();
});

$("#save-provider").addEventListener("click", () => {
  const endpoint = providerUrl.value.trim();
  if (endpoint && !/^https?:\/\//i.test(endpoint)) {
    providerUrl.setAttribute("aria-invalid", "true");
    showSnackbar("Enter a full HTTP or HTTPS endpoint URL.");
    return;
  }
  providerUrl.removeAttribute("aria-invalid");
  state.preferences.baseUrl = endpoint;
  showSnackbar("Provider draft kept in this tab only; it is not connected or saved.");
});

modelInput.addEventListener("input", () => {
  state.preferences.model = modelInput.value;
});

temperatureInput.addEventListener("input", () => {
  temperatureValue.value = Number(temperatureInput.value).toFixed(2);
  state.preferences.temperature = Number(temperatureInput.value);
});

$("#save-general").addEventListener("click", () => {
  const maxTokens = Number(maxTokensInput.value);
  const maxSteps = Number(maxStepsInput.value);
  if (!Number.isInteger(maxTokens) || maxTokens < 1 || maxTokens > 32768) {
    showSnackbar("Max tokens must be between 1 and 32768.");
    maxTokensInput.focus();
    return;
  }
  if (!Number.isInteger(maxSteps) || maxSteps < 1 || maxSteps > 100) {
    showSnackbar("Max steps must be between 1 and 100.");
    maxStepsInput.focus();
    return;
  }
  state.preferences.maxTokens = maxTokens;
  state.preferences.maxSteps = maxSteps;
  state.preferences.customPrompt = customPromptInput.value;
  state.preferences.streaming = $("#streaming").checked;
  showSnackbar("Preview settings saved in this tab only; no agent is connected.");
});

$("#clear-preview-data").addEventListener("click", () => {
  state.preferences = {
    provider: "openrouter",
    model: "openai/gpt-4o-mini",
    temperature: 0.2,
    maxTokens: 4096,
    maxSteps: 25,
    customPrompt: "",
    baseUrl: "",
    permission: "normal",
    sshHost: "",
    sshPort: "22",
    sshUser: "",
    sshDirectory: "",
    streaming: true,
  };
  providerSelect.value = state.preferences.provider;
  providerUrl.value = "";
  modelInput.value = state.preferences.model;
  temperatureInput.value = String(state.preferences.temperature);
  temperatureValue.value = state.preferences.temperature.toFixed(2);
  maxTokensInput.value = String(state.preferences.maxTokens);
  maxStepsInput.value = String(state.preferences.maxSteps);
  customPromptInput.value = "";
  $("#streaming").checked = true;
  permissionSelect.value = state.preferences.permission;
  permissionDescription.textContent = permissionDescriptions[state.preferences.permission];
  $("#ssh-host").value = "";
  $("#ssh-port").value = "22";
  $("#ssh-user").value = "";
  $("#ssh-directory").value = "";
  providerUrl.removeAttribute("aria-invalid");
  sessions.splice(0);
  activeId = null;
  promptEl.value = "";
  autosize();
  syncProviderDraft();
  updateChatHeader();
  renderThread();
  renderSessions();
  showSnackbar("Cleared this tab's drafts and conversations. Theme kept.");
});

permissionSelect.addEventListener("change", () => {
  state.preferences.permission = permissionSelect.value;
  permissionDescription.textContent = permissionDescriptions[permissionSelect.value];
});

for (const [id, key] of [
  ["ssh-host", "sshHost"],
  ["ssh-port", "sshPort"],
  ["ssh-user", "sshUser"],
  ["ssh-directory", "sshDirectory"],
]) {
  $(`#${id}`).addEventListener("input", (event) => {
    state.preferences[key] = event.currentTarget.value;
  });
}

/* About only requests public repository metadata; no user settings are sent. */
let aboutLoadPromise = null;
let aboutDataLoaded = false;
const aboutProfileCache = new Map();
const aboutProfilePromises = new Map();
const ABOUT_REPOSITORIES = [
  { fullName: "IAmTerika/freenerf", label: "FreeNerf fork" },
  { fullName: "TerikaCoder/freenerf", label: "Original FreeNerf repository" },
];

async function githubJson(url) {
  const response = await fetch(url, {
    headers: { Accept: "application/vnd.github+json" },
    signal: AbortSignal.timeout(8000),
  });
  if (!response.ok) throw new Error(`GitHub returned HTTP ${response.status}.`);
  return response.json();
}

function aboutRole(login) {
  if (login.toLowerCase() === "iamterika") return "Fork owner, maintainer, and current release author";
  if (login.toLowerCase() === "terikacoder") return "Original FreeNerf creator and upstream author";
  return "FreeNerf contributor";
}

function safeExternalUrl(value) {
  if (typeof value !== "string" || !value.trim()) return null;
  try {
    const candidate = value.trim();
    const url = new URL(/^[A-Za-z][A-Za-z0-9+.-]*:/.test(candidate) ? candidate : `https://${candidate}`);
    return url.protocol === "https:" || url.protocol === "http:" ? url.href : null;
  } catch {
    return null;
  }
}

function appendProfileLink(container, label, href) {
  const url = safeExternalUrl(href);
  if (!url) return;
  const link = document.createElement("a");
  link.className = "md-outlined-btn";
  link.href = url;
  link.target = "_blank";
  link.rel = "noopener noreferrer";
  link.textContent = label;
  container.append(link);
}

async function showAboutProfile(login) {
  if (!/^[A-Za-z0-9-]+$/.test(login)) return;
  const dialog = $("#about-person-dialog");
  const name = $("#about-person-name");
  const role = $("#about-person-role");
  const bio = $("#about-person-bio");
  const links = $("#about-person-links");
  dialog.dataset.profileLogin = login;
  name.textContent = `@${login}`;
  role.textContent = aboutRole(login);
  bio.textContent = "Loading public GitHub profile…";
  links.replaceChildren();
  appendProfileLink(links, "Open GitHub profile", `https://github.com/${encodeURIComponent(login)}`);
  dialog.showModal();

  if (!aboutProfileCache.has(login)) {
    let pending = aboutProfilePromises.get(login);
    if (!pending) {
      pending = githubJson(`https://api.github.com/users/${encodeURIComponent(login)}`);
      aboutProfilePromises.set(login, pending);
    }
    try {
      aboutProfileCache.set(login, await pending);
    } catch (error) {
      if (dialog.dataset.profileLogin === login) {
        bio.textContent = error instanceof Error
          ? `Could not load public profile details: ${error.message}`
          : "Could not load public profile details.";
      }
      return;
    } finally {
      aboutProfilePromises.delete(login);
    }
  }

  if (dialog.dataset.profileLogin !== login) return;
  const person = aboutProfileCache.get(login);
  name.textContent = person.name?.trim() ? `${person.name.trim()} · @${login}` : `@${login}`;
  bio.textContent = typeof person.bio === "string" && person.bio.trim()
    ? person.bio.trim()
    : "No public profile description is set.";
  appendProfileLink(links, "Website / blog", person.blog);
  if (typeof person.twitter_username === "string" && /^[A-Za-z0-9_]{1,15}$/.test(person.twitter_username)) {
    appendProfileLink(links, `X · @${person.twitter_username}`, `https://x.com/${person.twitter_username}`);
  }
  if (links.childElementCount === 1) {
    const note = document.createElement("p");
    note.className = "md-body-small";
    note.textContent = "No public website or social-media links are listed on this GitHub profile.";
    links.append(note);
  }
}

function renderReleaseHistory(groups) {
  const list = $("#about-history-list");
  list.replaceChildren();
  let releaseCount = 0;
  for (const group of groups) {
    const section = document.createElement("section");
    section.className = "about-history__group";
    const heading = document.createElement("h3");
    heading.className = "md-title-medium";
    heading.textContent = group.label;
    section.append(heading);
    if (group.error) {
      const error = document.createElement("p");
      error.className = "about-loading";
      error.textContent = `Could not load release history: ${group.error}`;
      section.append(error);
    } else if (group.releases.length === 0) {
      const empty = document.createElement("p");
      empty.className = "about-loading";
      empty.textContent = "No public releases were found.";
      section.append(empty);
    } else {
      for (const release of group.releases) {
        releaseCount += 1;
        const article = document.createElement("article");
        article.className = "about-history__release";
        const title = document.createElement("h4");
        title.className = "md-title-small";
        title.textContent = `${release.name || release.tag_name || "FreeNerf release"}${release.tag_name ? ` · ${release.tag_name}` : ""}`;
        const body = document.createElement("p");
        body.className = "md-body-small";
        body.textContent = typeof release.body === "string" && release.body.trim()
          ? release.body.trim()
          : "No changelog was provided for this release.";
        article.append(title, body);
        if (typeof release.html_url === "string" && release.html_url.startsWith(`https://github.com/${group.fullName}/releases/`)) {
          const link = document.createElement("a");
          link.className = "md-text-btn";
          link.href = release.html_url;
          link.target = "_blank";
          link.rel = "noopener noreferrer";
          link.textContent = "Open release on GitHub";
          article.append(link);
        }
        section.append(article);
      }
    }
    list.append(section);
  }
  if (!releaseCount) {
    const note = document.createElement("p");
    note.className = "about-loading";
    note.textContent = "Release history is unavailable while GitHub cannot be reached.";
    list.append(note);
  }
}

function renderContributors(contributors) {
  const list = $("#about-contributors");
  list.replaceChildren();
  const visible = contributors.filter((person) =>
    typeof person.login === "string" && /^[A-Za-z0-9-]+$/.test(person.login),
  );
  $("#about-contributor-count").textContent = String(visible.length);
  for (const person of visible) {
    const row = document.createElement("button");
    row.type = "button";
    row.className = "about-contributor";
    row.dataset.profileLogin = person.login;

    const avatar = document.createElement("img");
    if (typeof person.avatar_url === "string" && person.avatar_url.startsWith("https://avatars.githubusercontent.com/")) {
      avatar.src = person.avatar_url;
    }
    avatar.alt = "";
    avatar.loading = "lazy";

    const details = document.createElement("span");
    const name = document.createElement("strong");
    name.textContent = `@${person.login}`;
    const count = document.createElement("small");
    count.textContent = `${aboutRole(person.login)} · ${Number(person.contributions) || 0} contributions`;
    details.append(name, count);
    const externalIcon = document.createElement("span");
    externalIcon.className = "ms";
    externalIcon.textContent = "open_in_new";
    externalIcon.setAttribute("aria-hidden", "true");
    row.append(avatar, details, externalIcon);
    list.append(row);
  }
  $("#about-contributors-status").textContent = visible.length
    ? "Public contributors listed by GitHub."
    : "No public contributors were listed by GitHub.";
}

async function loadAbout(force = false) {
  if (aboutDataLoaded && !force) return;
  if (aboutLoadPromise && !force) return aboutLoadPromise;
  const releaseTitle = $("#about-release-title");
  const releaseBody = $("#about-release-body");
  const contributorStatus = $("#about-contributors-status");
  const historyList = $("#about-history-list");
  releaseTitle.textContent = "Loading release details…";
  releaseBody.textContent = "";
  contributorStatus.textContent = "Loading public contributor list…";
  historyList.replaceChildren(Object.assign(document.createElement("p"), {
    className: "about-loading",
    textContent: "Loading release history…",
  }));
  $("#about-retry").disabled = true;
  aboutLoadPromise = Promise.allSettled([
    githubJson("https://api.github.com/repos/IAmTerika/freenerf"),
    githubJson("https://api.github.com/repos/IAmTerika/freenerf/releases/latest"),
    githubJson("https://api.github.com/repos/IAmTerika/freenerf/contributors?per_page=100"),
    githubJson("https://api.github.com/repos/IAmTerika/freenerf/releases?per_page=100"),
    githubJson("https://api.github.com/repos/TerikaCoder/freenerf"),
    githubJson("https://api.github.com/repos/TerikaCoder/freenerf/contributors?per_page=100"),
    githubJson("https://api.github.com/repos/TerikaCoder/freenerf/releases?per_page=100"),
  ]).then(([repository, release, contributors, forkReleases, upstream, upstreamContributors, upstreamReleases]) => {
    if (repository.status === "fulfilled") {
      const repo = repository.value;
      if (typeof repo.description === "string" && repo.description.trim()) {
        $("#about-description").textContent = repo.description.trim();
      }
      if (typeof repo.full_name === "string") {
        $("#about-repo-label").textContent = repo.full_name;
      }
      const owner = repo.owner;
      if (owner && typeof owner.login === "string" && /^[A-Za-z0-9-]+$/.test(owner.login)) {
        $("#about-owner-name").textContent = `@${owner.login}`;
        if (typeof owner.avatar_url === "string" && owner.avatar_url.startsWith("https://avatars.githubusercontent.com/")) {
          $("#about-owner-avatar").src = owner.avatar_url;
        }
      }
    } else {
      const error = repository.reason instanceof Error
        ? repository.reason.message
        : String(repository.reason);
      $("#about-description").textContent = `Project description unavailable: ${error}`;
    }

    if (upstream.status === "fulfilled") {
      const description = typeof upstream.value.description === "string" && upstream.value.description.trim()
        ? upstream.value.description.trim()
        : "Original FreeNerf repository.";
      $("#about-upstream-description").textContent = `Original project: ${description}`;
    } else {
      $("#about-upstream-description").textContent = "Original repository details are unavailable right now.";
    }

    if (release.status === "fulfilled") {
      const item = release.value;
      const title = typeof item.name === "string" && item.name ? item.name : "FreeNerf release";
      const tag = typeof item.tag_name === "string" ? item.tag_name : "";
      releaseTitle.textContent = `${title}${tag ? ` · ${tag}` : ""}`;
      releaseBody.textContent = typeof item.body === "string" && item.body.trim()
        ? item.body.trim()
        : "No changelog was provided for this release.";
      if (typeof item.html_url === "string" && item.html_url.startsWith("https://github.com/IAmTerika/freenerf/")) {
        $("#about-release-link").href = item.html_url;
      }
      $("#about-version").textContent = `WEB PREVIEW · ${tag || "LATEST"}`;
    } else {
      const error = release.reason instanceof Error
        ? release.reason.message
        : String(release.reason);
      releaseTitle.textContent = `Release details unavailable: ${error}`;
    }

    const availableContributorLists = [
      contributors.status === "fulfilled" && Array.isArray(contributors.value) ? contributors.value : null,
      upstreamContributors.status === "fulfilled" && Array.isArray(upstreamContributors.value)
        ? upstreamContributors.value
        : null,
    ].filter(Array.isArray);
    if (availableContributorLists.length) {
      const merged = new Map();
      for (const people of availableContributorLists) {
        for (const person of people) {
          if (typeof person.login !== "string" || !/^[A-Za-z0-9-]+$/.test(person.login)) continue;
          const current = merged.get(person.login) || { ...person, contributions: 0 };
          current.contributions += Number(person.contributions) || 0;
          if (!current.avatar_url && typeof person.avatar_url === "string") current.avatar_url = person.avatar_url;
          merged.set(person.login, current);
        }
      }
      renderContributors([...merged.values()]);
      if (contributors.status === "rejected" || upstreamContributors.status === "rejected") {
        contributorStatus.textContent = "Contributor list loaded from available public repositories; one repository could not be reached.";
      }
    } else {
      $("#about-contributors").replaceChildren();
      $("#about-contributor-count").textContent = "—";
      const failures = [contributors, upstreamContributors]
        .filter((result) => result.status === "rejected")
        .map((result) => result.reason instanceof Error ? result.reason.message : String(result.reason));
      const error = failures.join(" ");
      contributorStatus.textContent = `Could not load contributors: ${error}`;
    }

    const releaseHistory = ABOUT_REPOSITORIES.map((repo, index) => {
      const result = index === 0 ? forkReleases : upstreamReleases;
      return {
        ...repo,
        releases: result.status === "fulfilled" && Array.isArray(result.value) ? result.value : [],
        error: result.status === "rejected" ? String(result.reason) : null,
      };
    });
    renderReleaseHistory(releaseHistory);
    aboutDataLoaded = true;
  }).finally(() => {
    aboutLoadPromise = null;
    $("#about-retry").disabled = false;
  });
  return aboutLoadPromise;
}

$("#about-retry")?.addEventListener("click", () => loadAbout(true));
$("#about-history-open")?.addEventListener("click", () => $("#about-history-dialog").showModal());
$("#panel-about")?.addEventListener("click", (event) => {
  const trigger = event.target.closest("[data-profile-login]");
  if (trigger) showAboutProfile(trigger.dataset.profileLogin);
});
document.querySelectorAll("[data-dialog-close]").forEach((button) => {
  button.addEventListener("click", () => document.getElementById(button.dataset.dialogClose)?.close());
});

/* ---- Composer ----------------------------------------------------------- */
function autosize() {
  promptEl.style.height = "auto";
  promptEl.style.height = `${Math.min(promptEl.scrollHeight, 160)}px`;
}

function send() {
  const value = promptEl.value.trim();
  if (!value) return;

  let session = activeSession();
  if (!session) {
    newSession();
    session = activeSession();
  }

  if (session.messages.length === 0) {
    session.title = value.length > 72 ? `${value.slice(0, 69)}…` : value;
    session.time = "now";
    updateChatHeader();
  }
  if (session.status === "closed") session.status = "open";

  session.messages.push({ type: "prompt", text: value });
  session.messages.push({
    type: "notice",
    text: "I can't answer or edit files here: no FreeNerf agent is connected, and this browser has no workspace. A secure remote gateway is required; browsers cannot connect to SSH directly. Your message was not sent to an AI model and no files were changed.",
  });
  session.activity = "Offline preview";
  promptEl.value = "";
  autosize();
  updateChatHeader();
  renderThread();
  renderSessions();
}

sendBtn.addEventListener("click", send);
promptEl.addEventListener("input", autosize);
promptEl.addEventListener("keydown", (event) => {
  if (event.key === "Enter" && !event.shiftKey) {
    event.preventDefault();
    send();
  }
});

thread.addEventListener("click", (event) => {
  const suggestion = event.target.closest("[data-suggestion], [data-go], [data-external]");
  if (!suggestion) return;
  if (suggestion.dataset.go) {
    go(suggestion.dataset.go);
    return;
  }
  if (suggestion.dataset.external) {
    window.open(suggestion.dataset.external, "_blank", "noopener,noreferrer");
    return;
  }
  promptEl.value = suggestion.dataset.suggestion;
  autosize();
  promptEl.focus();
});

$("#attach-btn").addEventListener("click", () => {
  showSnackbar("File attachments are unavailable until a trusted remote agent is connected.");
});

chatMenuBtn.addEventListener("click", () => {
  const session = activeSession();
  if (!session) {
    showSnackbar("No session yet — send a prompt to start one.");
    return;
  }
  openSessionMenu(chatMenuBtn, session);
});

/* ---- Sessions controls -------------------------------------------------- */
newSessionBtn.addEventListener("click", newSession);

$$("[data-filter]").forEach((chip) => {
  chip.addEventListener("click", () => {
    state.filter = chip.dataset.filter;
    $$("[data-filter]").forEach((other) =>
      other.setAttribute("aria-pressed", String(other.dataset.filter === state.filter)),
    );
    renderSessions();
  });
});

searchToggle.addEventListener("click", () => {
  const open = sessionsSearch.hidden;
  sessionsSearch.hidden = !open;
  searchToggle.setAttribute("aria-expanded", String(open));
  if (open) {
    sessionSearch.focus();
  } else {
    sessionSearch.value = "";
    state.query = "";
    renderSessions();
  }
});

sessionSearch.addEventListener("input", () => {
  state.query = sessionSearch.value;
  renderSessions();
});

sessionsScroll.addEventListener(
  "scroll",
  () => {
    sessionsBar.classList.toggle("is-collapsed", sessionsScroll.scrollTop > 16);
  },
  { passive: true },
);

chatScroll.addEventListener(
  "scroll",
  () => {
    chatBar.classList.toggle("is-scrolled", chatScroll.scrollTop > 2);
  },
  { passive: true },
);

sessionsScroll.addEventListener("scroll", closeMenu, { passive: true });
chatScroll.addEventListener("scroll", closeMenu, { passive: true });
$("#settings-scroll").addEventListener("scroll", closeMenu, { passive: true });

/* ---- Snackbar ----------------------------------------------------------- */
function hideSnackbar() {
  snackbar.classList.remove("is-visible");
  window.setTimeout(() => {
    if (!snackbar.classList.contains("is-visible")) snackbar.hidden = true;
  }, 250);
}

function showSnackbar(message, actionLabel, onAction) {
  window.clearTimeout(snackbarTimer);
  snackbar.innerHTML = "";
  const text = document.createElement("span");
  text.textContent = message;
  snackbar.append(text);

  if (actionLabel) {
    const action = document.createElement("button");
    action.type = "button";
    action.className = "md-snackbar__action";
    action.textContent = actionLabel;
    action.addEventListener("click", () => {
      hideSnackbar();
      if (typeof onAction === "function") onAction();
    });
    snackbar.append(action);
  }

  snackbar.hidden = false;
  requestAnimationFrame(() => snackbar.classList.add("is-visible"));
  snackbarTimer = window.setTimeout(hideSnackbar, 6000);
}

/* ---- Menu dismissal ----------------------------------------------------- */
document.addEventListener("pointerdown", (event) => {
  if (sessionMenu.hidden) return;
  if (sessionMenu.contains(event.target)) return;
  closeMenu();
});

document.addEventListener("keydown", (event) => {
  if (event.key === "Escape") closeMenu();
  if (event.key === "Escape" && state.screen === "settings" && state.settingsCategory) {
    showSettingsCategory();
  }
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === "k") {
    event.preventDefault();
    go("chat");
    promptEl.focus();
  }
});

window.addEventListener("resize", closeMenu);

/* ---- Ripple ------------------------------------------------------------- */
document.addEventListener("pointerdown", (event) => {
  const target = event.target.closest(
    ".md-filled-btn, .md-tonal-btn, .md-outlined-btn, .md-text-btn, .md-fab, .md-icon-btn, .md-chip, .md-nav-item, .md-nav-bar-item, .session-card__main, .suggestion, .settings-category, .md-segmented__item",
  );
  if (!target || target.disabled) return;

  const rect = target.getBoundingClientRect();
  const size = Math.max(rect.width, rect.height);
  const ripple = document.createElement("span");
  ripple.className = "ripple";
  ripple.style.width = `${size}px`;
  ripple.style.height = `${size}px`;
  ripple.style.left = `${event.clientX - rect.left - size / 2}px`;
  ripple.style.top = `${event.clientY - rect.top - size / 2}px`;
  target.append(ripple);
  window.setTimeout(() => ripple.remove(), 600);
});

/* ---- Start -------------------------------------------------------------- */
renderSessions();
applyTheme();
showSettingsCategory();
syncProviderDraft();
updateChatHeader();
autosize();

const initial = location.hash.replace("#", "");
go(["home", "chat", "sessions", "settings"].includes(initial) ? initial : "home");
