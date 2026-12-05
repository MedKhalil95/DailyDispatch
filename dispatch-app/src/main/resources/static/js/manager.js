"use strict";
let locations = [];
let locationsById = {};
const rowsById = {};
function locationByName(name) {
    return locations.find((l) => l.name === name);
}
function normalizeForSearch(s) {
    return s
        .toLowerCase()
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .replace(/[^\p{L}\p{N}\s]/gu, " ")
        .replace(/\s+/g, " ")
        .trim();
}
function fuzzyScore(query, target) {
    const q = normalizeForSearch(query);
    const tg = normalizeForSearch(target);
    if (!q)
        return 1;
    if (tg === q)
        return 100;
    if (tg.startsWith(q))
        return 80;
    if (tg.includes(q))
        return 60;
    const qTokens = q.split(" ").filter(Boolean);
    const tTokens = tg.split(" ").filter(Boolean);
    if (qTokens.length === 0 || tTokens.length === 0)
        return 0;
    let hits = 0;
    qTokens.forEach((qt) => {
        if (tTokens.some((tt) => tt.includes(qt) || qt.includes(tt)))
            hits++;
    });
    if (hits === 0)
        return 0;
    return 20 + (hits / qTokens.length) * 30;
}
function searchSavedLocations(query, limit = 6) {
    if (!query.trim()) {
        return locations.slice().sort((a, b) => a.name.localeCompare(b.name)).slice(0, limit);
    }
    return locations
        .map((l) => ({ l, score: fuzzyScore(query, l.name) }))
        .filter((x) => x.score > 0)
        .sort((a, b) => b.score - a.score)
        .slice(0, limit)
        .map((x) => x.l);
}
function debounce(fn, ms) {
    let timer = null;
    return ((...args) => {
        if (timer)
            clearTimeout(timer);
        timer = setTimeout(() => fn(...args), ms);
    });
}
const geocodeCache = {};
async function geocodeSearch(query) {
    const key = normalizeForSearch(query);
    if (!key || query.trim().length < 3)
        return [];
    if (geocodeCache[key])
        return geocodeCache[key];
    try {
        const results = await fetchJSON(`/api/geocode?q=${encodeURIComponent(query)}`);
        geocodeCache[key] = results;
        return results;
    }
    catch (_) {
        return [];
    }
}
function currentLocationLabel(username) {
    const emp = employeesState[username];
    if (!emp)
        return null;
    const status = emp.online ? t("current_location_live") : t("current_location_agency");
    return `📍 ${emp.display_name} — ${status}`;
}
function createCombo(inputId, listId, noteId, allowCurrent) {
    return {
        input: document.getElementById(inputId),
        list: document.getElementById(listId),
        note: noteId ? document.getElementById(noteId) : null,
        allowCurrent,
        isCurrent: false,
        resolved: null,
        items: [],
        activeIndex: -1,
        requestToken: 0,
    };
}
function setComboNote(combo, text, isError = false) {
    if (!combo.note)
        return;
    combo.note.textContent = text;
    combo.note.className = `combo-note ${isError ? "err" : "ok"}`;
    if (text)
        setTimeout(() => { if (combo.note)
            combo.note.textContent = ""; }, 4000);
}
function closeComboList(combo) {
    combo.list.hidden = true;
    combo.list.innerHTML = "";
    combo.activeIndex = -1;
}
function comboItemHtml(item, index, active) {
    const badge = item.kind === "search" ? `<span class="combo-badge">${t("combo_new_badge")}</span>` : "";
    return `
    <li class="combo-item${active ? " is-active" : ""}" data-index="${index}" role="option">
      <span class="combo-item-main"><span dir="auto">${escapeHtml(item.label)}</span>${badge}</span>
      ${item.sublabel ? `<span class="combo-item-sub" dir="auto">${escapeHtml(item.sublabel)}</span>` : ""}
    </li>`;
}
function renderComboList(combo, groups, loading) {
    combo.items = groups.flatMap((g) => g.items);
    combo.activeIndex = combo.items.length > 0 ? 0 : -1;
    let html = "";
    let index = 0;
    for (const group of groups) {
        if (group.items.length === 0)
            continue;
        if (group.label)
            html += `<li class="combo-group-label">${escapeHtml(group.label)}</li>`;
        for (const item of group.items) {
            html += comboItemHtml(item, index, index === combo.activeIndex);
            index++;
        }
    }
    if (!html) {
        html = `<li class="combo-empty">${loading ? t("combo_searching") : t("combo_no_results")}</li>`;
    }
    else if (loading) {
        html += `<li class="combo-loading">${t("combo_searching")}</li>`;
    }
    combo.list.innerHTML = html;
    combo.list.hidden = false;
}
function localSuggestionsFor(combo, query) {
    const groups = [];
    if (combo.allowCurrent) {
        const employeeSel = document.getElementById("f-employee");
        const username = employeeSel ? employeeSel.value : "";
        const label = username ? currentLocationLabel(username) : null;
        if (label && fuzzyScore(query, label) > 0) {
            groups.push({ label: null, items: [{ kind: "current", label, sublabel: "" }] });
        }
    }
    const saved = searchSavedLocations(query).map((l) => ({
        kind: "saved",
        label: l.name,
        sublabel: `${l.lat.toFixed(4)}, ${l.lng.toFixed(4)}`,
        lat: l.lat,
        lng: l.lng,
    }));
    groups.push({ label: t("combo_saved_group"), items: saved });
    return groups;
}
async function openCombo(combo) {
    const query = combo.input.value;
    const groups = localSuggestionsFor(combo, query);
    const savedNames = new Set(locations.map((l) => normalizeForSearch(l.name)));
    renderComboList(combo, groups, query.trim().length >= 3);
    if (query.trim().length < 3)
        return;
    const token = ++combo.requestToken;
    const results = await geocodeSearch(query);
    if (token !== combo.requestToken || combo.input.value !== query)
        return;
    const searchItems = results
        .filter((r) => !savedNames.has(normalizeForSearch(r.short_name)))
        .slice(0, 5)
        .map((r) => ({ kind: "search", label: r.short_name, sublabel: r.name, lat: r.lat, lng: r.lng }));
    renderComboList(combo, [...groups, { label: t("combo_search_group"), items: searchItems }], false);
}
const debouncedOpenCombo = debounce((combo) => openCombo(combo), 300);
async function selectComboItem(combo, item) {
    combo.isCurrent = false;
    combo.resolved = null;
    if (item.kind === "current") {
        combo.input.value = item.label;
        combo.isCurrent = true;
        closeComboList(combo);
        return;
    }
    if (item.kind === "saved") {
        combo.input.value = item.label;
        combo.resolved = { name: item.label, lat: item.lat, lng: item.lng };
        closeComboList(combo);
        return;
    }
    combo.input.value = item.label;
    closeComboList(combo);
    setComboNote(combo, t("combo_searching"));
    try {
        const saved = await fetchJSON("/api/locations", {
            method: "POST",
            body: JSON.stringify({ name: item.label, lat: item.lat, lng: item.lng, upsert: true }),
        });
        if (!locations.find((l) => l.id === saved.id))
            locations.push(saved);
        combo.resolved = { name: saved.name, lat: saved.lat, lng: saved.lng };
        combo.input.value = saved.name;
        setComboNote(combo, t("combo_new_location_saved"));
    }
    catch (err) {
        combo.resolved = { name: item.label, lat: item.lat, lng: item.lng };
        setComboNote(combo, err.message || t("could_not_save_location"), true);
    }
}
function applyResolvedToCombo(combo, name, lat, lng) {
    combo.isCurrent = false;
    combo.resolved = { name, lat, lng };
    combo.input.value = name;
    closeComboList(combo);
}
function setupCombo(combo) {
    combo.input.addEventListener("input", () => {
        combo.isCurrent = false;
        combo.resolved = null;
        debouncedOpenCombo(combo);
    });
    combo.input.addEventListener("focus", () => openCombo(combo));
    combo.input.addEventListener("blur", () => {
        setTimeout(() => closeComboList(combo), 150);
    });
    combo.input.addEventListener("keydown", (e) => {
        if (combo.list.hidden || combo.items.length === 0)
            return;
        if (e.key === "ArrowDown") {
            e.preventDefault();
            combo.activeIndex = Math.min(combo.activeIndex + 1, combo.items.length - 1);
            combo.list.querySelectorAll(".combo-item").forEach((el, i) => el.classList.toggle("is-active", i === combo.activeIndex));
        }
        else if (e.key === "ArrowUp") {
            e.preventDefault();
            combo.activeIndex = Math.max(combo.activeIndex - 1, 0);
            combo.list.querySelectorAll(".combo-item").forEach((el, i) => el.classList.toggle("is-active", i === combo.activeIndex));
        }
        else if (e.key === "Enter") {
            if (combo.activeIndex >= 0 && combo.items[combo.activeIndex]) {
                e.preventDefault();
                selectComboItem(combo, combo.items[combo.activeIndex]);
            }
        }
        else if (e.key === "Escape") {
            closeComboList(combo);
        }
    });
    combo.list.addEventListener("mousedown", (e) => {
        e.preventDefault();
        const li = e.target.closest(".combo-item");
        if (!li)
            return;
        const index = Number(li.dataset.index);
        const item = combo.items[index];
        if (item)
            selectComboItem(combo, item);
    });
}
function renderLocationList() {
    const list = document.getElementById("loc-list");
    list.innerHTML = locations
        .slice()
        .sort((a, b) => a.name.localeCompare(b.name))
        .map((l) => `<li><span>${escapeHtml(l.name)}</span><span class="coords">${l.lat.toFixed(4)}, ${l.lng.toFixed(4)}</span></li>`)
        .join("");
}
function escapeHtml(s) {
    const div = document.createElement("div");
    div.textContent = s;
    return div.innerHTML;
}
async function loadLocations() {
    locations = await fetchJSON("/api/locations");
    locationsById = Object.fromEntries(locations.map((l) => [l.name, l]));
    renderLocationList();
}
function statusOptionsHtml(current) {
    const statuses = ["assigned", "en_route", "done", "cancelled"];
    return statuses
        .map((s) => `<option value="${s}" ${s === current ? "selected" : ""}>${statusLabel(s)}</option>`)
        .join("");
}
function buildRow(task) {
    const tr = document.createElement("tr");
    tr.dataset.id = String(task.id);
    tr.dataset.status = task.status;
    fillRow(tr, task);
    return tr;
}
function fillRow(tr, task) {
    tr.innerHTML = `
    <td class="employee-cell" dir="auto">${escapeHtml(task.employee_name)}</td>
    <td class="person-cell">${escapeHtml(task.person_name)}</td>
    <td class="route-cell">${escapeHtml(task.from_location)}<span class="arrow">→</span>${escapeHtml(task.to_location)}</td>
    <td class="time-cell">${escapeHtml(task.task_time || "—")}</td>
    <td>
      <select class="status-select" data-id="${task.id}">
        ${statusOptionsHtml(task.status)}
      </select>
    </td>
    <td class="time-cell" data-updated="${task.updated_at}">${timeAgo(task.updated_at)}</td>
    <td><button class="row-action" data-id="${task.id}" title="${t("delete_task")}" aria-label="${t("delete_task")}">✕</button></td>
  `;
    tr.dataset.status = task.status;
}
function renderEmptyBoard() {
    const body = document.getElementById("board-body");
    body.innerHTML = `<tr><td colspan="7" class="empty-state">${t("board_empty")}</td></tr>`;
}
async function loadBoard() {
    const dateInput = document.getElementById("board-date");
    const body = document.getElementById("board-body");
    body.innerHTML = `<tr><td colspan="7" class="empty-state">${t("board_loading")}</td></tr>`;
    Object.keys(rowsById).forEach((k) => delete rowsById[+k]);
    const tasks = await fetchJSON(`/api/tasks?date=${dateInput.value}`);
    if (tasks.length === 0) {
        renderEmptyBoard();
        return;
    }
    body.innerHTML = "";
    tasks.forEach((t) => {
        const row = buildRow(t);
        body.appendChild(row);
        rowsById[t.id] = row;
    });
}
function currentBoardDate() {
    return document.getElementById("board-date").value;
}
function handleTaskCreated(task) {
    if (task.task_date !== currentBoardDate())
        return;
    const body = document.getElementById("board-body");
    if (!rowsById[task.id] && body.querySelector(".empty-state")) {
        body.innerHTML = "";
    }
    const row = buildRow(task);
    row.classList.add("is-new");
    body.appendChild(row);
    rowsById[task.id] = row;
}
function handleTaskUpdated(task) {
    if (task.task_date !== currentBoardDate())
        return;
    const row = rowsById[task.id];
    if (!row) {
        handleTaskCreated(task);
        return;
    }
    fillRow(row, task);
    row.classList.add("is-updated");
    setTimeout(() => row.classList.remove("is-updated"), 1200);
}
function handleTaskDeleted(payload) {
    const row = rowsById[payload.id];
    if (row) {
        row.remove();
        delete rowsById[payload.id];
    }
    const body = document.getElementById("board-body");
    if (body.children.length === 0)
        renderEmptyBoard();
}
function tickRelativeTimes() {
    document.querySelectorAll(".time-cell[data-updated]").forEach((cell) => {
        const iso = cell.dataset.updated;
        if (iso)
            cell.textContent = timeAgo(iso);
    });
}
let liveMap = null;
const locationMarkers = {};
const employeeMarkers = {};
let employeesState = {};
let pickMode = "from";
function jitterForOfflineEmployee(username) {
    const order = Object.keys(APP_EMPLOYEE_ORDER_CACHE || {});
    const idx = order.indexOf(username);
    const n = Math.max(order.length, 1);
    const angle = (idx >= 0 ? idx : 0) * ((2 * Math.PI) / n);
    const radiusDeg = 0.0015;
    return { lat: Math.sin(angle) * radiusDeg, lng: Math.cos(angle) * radiusDeg };
}
let APP_EMPLOYEE_ORDER_CACHE = {};
function locationDivIcon() {
    return L.divIcon({
        className: "",
        html: `<div class="map-marker-icon loc"><span>📍</span></div>`,
        iconSize: [30, 30],
        iconAnchor: [15, 30],
        popupAnchor: [0, -28],
    });
}
function employeeDivIcon(online) {
    return L.divIcon({
        className: "",
        html: `<div class="map-marker-icon ${online ? "employee-online" : "employee-offline"}"><span>🚗</span></div>`,
        iconSize: [30, 30],
        iconAnchor: [15, 30],
        popupAnchor: [0, -28],
    });
}
function initLiveMap() {
    liveMap = L.map("live-map").setView([36.85, 10.22], 11);
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
        attribution: "© OpenStreetMap contributors",
    }).addTo(liveMap);
}
function renderLocationMarkersOnLiveMap() {
    locations.forEach((loc) => {
        if (locationMarkers[loc.name])
            return;
        const marker = L.marker([loc.lat, loc.lng], { icon: locationDivIcon() }).addTo(liveMap);
        marker.bindPopup(`<p class="popup-title">${escapeHtml(loc.name)}</p><span class="popup-meta">${loc.lat.toFixed(4)}, ${loc.lng.toFixed(4)}</span>`);
        marker.on("click", () => {
            applyResolvedToCombo(pickMode === "from" ? fromCombo : toCombo, loc.name, loc.lat, loc.lng);
            flashPickHint(`${pickMode === "from" ? t("pick_from") : t("pick_to")}: ${loc.name}`);
        });
        locationMarkers[loc.name] = marker;
    });
}
function flashPickHint(text) {
    const hint = document.querySelector(".pick-hint");
    if (!hint)
        return;
    hint.textContent = text;
    setTimeout(() => {
        hint.textContent = t("pick_hint");
    }, 2200);
}
function employeePopupHtml(emp) {
    const status = emp.online
        ? t("popup_live_updated", { time: timeAgo(emp.updated_at) })
        : t("popup_not_checked_in");
    const phone = emp.phone
        ? `<a class="popup-phone" href="tel:${emp.phone.replace(/\s+/g, "")}">${escapeHtml(emp.phone)}</a>`
        : "";
    return `
    <p class="popup-title" dir="auto">${escapeHtml(emp.display_name)}</p>
    <span class="popup-meta">${status}</span><br>
    ${phone}
    <button class="popup-btn" data-assign="${emp.username}">${t("popup_assign_button")}</button>
  `;
}
function upsertEmployeeMarker(emp) {
    employeesState[emp.username] = emp;
    const offset = emp.online ? { lat: 0, lng: 0 } : jitterForOfflineEmployee(emp.username);
    const latlng = [emp.lat + offset.lat, emp.lng + offset.lng];
    if (employeeMarkers[emp.username]) {
        const marker = employeeMarkers[emp.username];
        marker.setLatLng(latlng);
        marker.setIcon(employeeDivIcon(emp.online));
        marker.setPopupContent(employeePopupHtml(emp));
    }
    else {
        const marker = L.marker(latlng, { icon: employeeDivIcon(emp.online) }).addTo(liveMap);
        marker.bindPopup(employeePopupHtml(emp));
        marker.on("popupopen", () => {
            const btn = document.querySelector(`.popup-btn[data-assign="${emp.username}"]`);
            btn === null || btn === void 0 ? void 0 : btn.addEventListener("click", () => assignFormTo(emp.username));
        });
        employeeMarkers[emp.username] = marker;
    }
    renderRoster();
    const employeeSel = document.getElementById("f-employee");
    if (fromCombo.isCurrent && employeeSel && employeeSel.value === emp.username) {
        const label = currentLocationLabel(emp.username);
        if (label)
            fromCombo.input.value = label;
    }
}
function assignFormTo(username) {
    var _a;
    const select = document.getElementById("f-employee");
    select.value = username;
    liveMap.closePopup();
    document.getElementById("f-person").focus();
    (_a = document.getElementById("task-form")) === null || _a === void 0 ? void 0 : _a.scrollIntoView({ behavior: "smooth", block: "center" });
}
function renderRoster() {
    const roster = document.getElementById("employee-roster");
    const items = Object.values(employeesState).sort((a, b) => a.display_name.localeCompare(b.display_name));
    roster.innerHTML = items
        .map((emp) => `
      <li>
        <span class="name" dir="auto">${escapeHtml(emp.display_name)}</span>
        <span class="roster-meta">
          ${emp.phone ? `<a class="phone-link" href="tel:${emp.phone.replace(/\s+/g, "")}">${escapeHtml(emp.phone)}</a>` : ""}
          <span class="online-tag ${emp.online ? "is-online" : ""}"><span class="dot"></span>${emp.online ? t("roster_live") : t("roster_at_agency")}</span>
        </span>
      </li>`)
        .join("");
}
async function loadEmployeeLocations() {
    const emps = await fetchJSON("/api/employee-locations");
    APP_EMPLOYEE_ORDER_CACHE = Object.fromEntries(emps.map((e) => [e.username, true]));
    emps.forEach((e) => upsertEmployeeMarker(e));
}
function setupPickModeButtons() {
    document.querySelectorAll(".pick-mode-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            document.querySelectorAll(".pick-mode-btn").forEach((b) => b.classList.remove("active"));
            btn.classList.add("active");
            pickMode = btn.dataset.mode;
        });
    });
}
let fromCombo;
let toCombo;
function setupForm() {
    const form = document.getElementById("task-form");
    const msg = document.getElementById("form-msg");
    const swapBtn = document.getElementById("swap-btn");
    fromCombo = createCombo("f-from", "f-from-list", "f-from-note", true);
    toCombo = createCombo("f-to", "f-to-list", "f-to-note", false);
    setupCombo(fromCombo);
    setupCombo(toCombo);
    swapBtn.addEventListener("click", () => {
        if (fromCombo.isCurrent)
            return;
        const fromText = fromCombo.input.value;
        const fromResolved = fromCombo.resolved;
        fromCombo.input.value = toCombo.input.value;
        fromCombo.resolved = toCombo.resolved;
        toCombo.input.value = fromText;
        toCombo.resolved = fromResolved;
    });
    document.getElementById("f-employee").addEventListener("change", (e) => {
        const username = e.target.value;
        if (fromCombo.isCurrent) {
            const label = username ? currentLocationLabel(username) : null;
            fromCombo.input.value = label || "";
            if (!label)
                fromCombo.isCurrent = false;
        }
    });
    form.addEventListener("submit", async (e) => {
        e.preventDefault();
        msg.textContent = "";
        msg.className = "form-msg";
        const employee = document.getElementById("f-employee").value;
        const person = document.getElementById("f-person").value.trim();
        const to = toCombo.input.value.trim();
        const taskDate = document.getElementById("f-date").value;
        const taskTime = document.getElementById("f-time").value;
        const notes = document.getElementById("f-notes").value.trim();
        const from = fromCombo.isCurrent ? resolveCurrentLocationValue(employee) : fromCombo.input.value.trim();
        const submitBtn = form.querySelector("button[type=submit]");
        submitBtn.disabled = true;
        try {
            await fetchJSON("/api/tasks", {
                method: "POST",
                body: JSON.stringify({
                    employee_username: employee,
                    person_name: person,
                    from_location: from,
                    to_location: to,
                    task_date: taskDate,
                    task_time: taskTime,
                    notes,
                }),
            });
            msg.textContent = t("task_assigned");
            msg.className = "form-msg ok";
            document.getElementById("f-person").value = "";
            document.getElementById("f-notes").value = "";
            document.getElementById("f-employee").selectedIndex = 0;
            if (fromCombo.isCurrent) {
                fromCombo.isCurrent = false;
                fromCombo.resolved = null;
                fromCombo.input.value = "";
            }
            if (taskDate === currentBoardDate()) {
            }
        }
        catch (err) {
            msg.textContent = err.message || t("could_not_assign");
            msg.className = "form-msg err";
        }
        finally {
            submitBtn.disabled = false;
        }
    });
    document.getElementById("board-body").addEventListener("change", async (e) => {
        const target = e.target;
        if (!target.classList.contains("status-select"))
            return;
        const select = target;
        const id = Number(select.dataset.id);
        try {
            await fetchJSON(`/api/tasks/${id}`, {
                method: "PATCH",
                body: JSON.stringify({ status: select.value }),
            });
        }
        catch (err) {
            alert(err.message || t("could_not_update_status"));
        }
    });
    document.getElementById("board-body").addEventListener("click", async (e) => {
        const target = e.target;
        if (!target.classList.contains("row-action"))
            return;
        const id = Number(target.dataset.id);
        if (!confirm(t("delete_confirm")))
            return;
        try {
            await fetchJSON(`/api/tasks/${id}`, { method: "DELETE" });
        }
        catch (err) {
            alert(err.message || t("could_not_delete"));
        }
    });
    document.getElementById("board-date").addEventListener("change", loadBoard);
}
function resolveCurrentLocationValue(employeeUsername) {
    const emp = employeesState[employeeUsername];
    if (!emp)
        return fromCombo.input.value.trim();
    const status = emp.online ? t("current_location_live") : t("current_location_agency");
    return `${emp.display_name} — ${status} (${emp.lat.toFixed(4)}, ${emp.lng.toFixed(4)})`;
}
function setupTabs() {
    const buttons = document.querySelectorAll(".tab-btn");
    buttons.forEach((btn) => {
        btn.addEventListener("click", () => {
            buttons.forEach((b) => b.classList.remove("active"));
            btn.classList.add("active");
            const target = btn.dataset.tab;
            document.getElementById("tab-assign").style.display = target === "assign" ? "" : "none";
            document.getElementById("tab-locations").style.display = target === "locations" ? "" : "none";
            if (target === "locations")
                initMapPicker();
        });
    });
}
let mapPicker = null;
let pickerMarker = null;
function initMapPicker() {
    if (mapPicker) {
        mapPicker.invalidateSize();
        return;
    }
    mapPicker = L.map("map-picker").setView([36.85, 10.22], 11);
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
        attribution: "© OpenStreetMap contributors",
    }).addTo(mapPicker);
    mapPicker.on("click", (e) => {
        const { lat, lng } = e.latlng;
        document.getElementById("loc-lat").value = lat.toFixed(6);
        document.getElementById("loc-lng").value = lng.toFixed(6);
        if (pickerMarker) {
            pickerMarker.setLatLng(e.latlng);
        }
        else {
            pickerMarker = L.marker(e.latlng).addTo(mapPicker);
        }
    });
}
function setupLocationSearch() {
    const combo = createCombo("loc-search", "loc-search-list", null, false);
    combo.input.addEventListener("input", () => {
        debouncedOpenCombo(combo);
    });
    combo.input.addEventListener("focus", () => openCombo(combo));
    combo.input.addEventListener("blur", () => setTimeout(() => closeComboList(combo), 150));
    combo.list.addEventListener("mousedown", (e) => {
        e.preventDefault();
        const li = e.target.closest(".combo-item");
        if (!li)
            return;
        const item = combo.items[Number(li.dataset.index)];
        if (!item || item.lat === undefined || item.lng === undefined)
            return;
        combo.input.value = item.label;
        closeComboList(combo);
        document.getElementById("loc-name").value = item.label;
        document.getElementById("loc-lat").value = item.lat.toFixed(6);
        document.getElementById("loc-lng").value = item.lng.toFixed(6);
        initMapPicker();
        const latlng = { lat: item.lat, lng: item.lng };
        mapPicker.setView(latlng, 15);
        if (pickerMarker)
            pickerMarker.setLatLng(latlng);
        else
            pickerMarker = L.marker(latlng).addTo(mapPicker);
    });
}
function setupLocationForm() {
    const btn = document.getElementById("loc-save-btn");
    const msg = document.getElementById("loc-msg");
    btn.addEventListener("click", async () => {
        const name = document.getElementById("loc-name").value.trim();
        const lat = document.getElementById("loc-lat").value;
        const lng = document.getElementById("loc-lng").value;
        if (!name || !lat || !lng) {
            msg.textContent = t("pick_point_hint");
            msg.className = "form-msg err";
            return;
        }
        try {
            await fetchJSON("/api/locations", {
                method: "POST",
                body: JSON.stringify({ name, lat: Number(lat), lng: Number(lng) }),
            });
            msg.textContent = t("location_saved");
            msg.className = "form-msg ok";
            document.getElementById("loc-name").value = "";
            document.getElementById("loc-lat").value = "";
            document.getElementById("loc-lng").value = "";
            document.getElementById("loc-search").value = "";
            if (pickerMarker) {
                mapPicker.removeLayer(pickerMarker);
                pickerMarker = null;
            }
        }
        catch (err) {
            msg.textContent = err.message || t("could_not_save_location");
            msg.className = "form-msg err";
        }
    });
}
async function initManager() {
    setupForm();
    setupTabs();
    setupLocationForm();
    setupLocationSearch();
    setupPickModeButtons();
    initLiveMap();
    const timeInput = document.getElementById("f-time");
    if (timeInput && !timeInput.value) {
        const now = new Date();
        timeInput.value = `${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`;
    }
    await loadLocations();
    renderLocationMarkersOnLiveMap();
    await loadEmployeeLocations();
    await loadBoard();
    const socket = connectSocket();
    socket.on("task_created", handleTaskCreated);
    socket.on("task_updated", handleTaskUpdated);
    socket.on("task_deleted", handleTaskDeleted);
    socket.on("employee_location_updated", (emp) => upsertEmployeeMarker(emp));
    socket.on("locations_changed", (loc) => {
        if (!locations.find((l) => l.id === loc.id)) {
            locations.push(loc);
            renderLocationList();
            renderLocationMarkersOnLiveMap();
        }
    });
    setInterval(tickRelativeTimes, 30000);
    window.addEventListener("langchange", () => {
        renderLocationList();
        renderLocationMarkersOnLiveMap();
        renderRoster();
        loadBoard();
    });
}
initManager();
