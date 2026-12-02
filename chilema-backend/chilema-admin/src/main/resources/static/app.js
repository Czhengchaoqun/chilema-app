(function () {
  'use strict';

  var PAGE_SIZE = 20;
  var TOKEN_KEY = 'recipe_admin_token';
  var AUDIT = { 0: ['正常', 'green'], 1: ['待审核', 'orange'], 2: ['已下架', 'red'] };
  var MEAL = { OPEN: ['点菜中', 'orange'], CLOSED: ['已结束', ''], DISSOLVED: ['已解散', 'red'] };
  var IMAGE = { PENDING: ['检测中', ''], PASS: ['通过', 'green'], REVIEW: ['待复核', 'orange'], RISKY: ['违规已删', 'red'], DELETED: ['已删除', 'red'] };

  // 图标：24x24 画布上的线条路径
  var ICONS = {
    bowl: 'M3 11h18a9 9 0 0 1-18 0zM9 20h6M9 4c0 1.5 1 1.5 1 3M14 4c0 1.5 1 1.5 1 3',
    grid: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z',
    book: 'M5 4h11a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3zM5 17a3 3 0 0 1 3-3h11M9 8h6',
    flag: 'M5 21V4M5 4h11l-2 4 2 4H5',
    image: 'M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15 9.5h.01',
    table: 'M3 10h18M6 10v9M18 10v9M5 6h14a2 2 0 0 1 2 2v2H3V8a2 2 0 0 1 2-2z',
    users: 'M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zM2.5 20a6.5 6.5 0 0 1 13 0M16 4.5a3.5 3.5 0 0 1 0 6.5M18 14.5a6 6 0 0 1 3.5 5.5',
    shield: 'M12 3l8 3v6c0 4.5-3.2 8-8 9-4.8-1-8-4.5-8-9V6zM9 12l2 2 4-4',
    key: 'M8 20a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM11 13l9-9M16 8l3 3M13.5 10.5l2 2',
    list: 'M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01',
    folder: 'M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z',
    settings: 'M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM19 12l2-1-2-4-2 1-2-1.2V4h-4v2.8L9 8 7 7l-2 4 2 1v0l-2 1 2 4 2-1 2 1.2V20h4v-2.8l2-1.2 2 1 2-4z',
    chevron: 'M6 9l6 6 6-6',
    logout: 'M10 4H5v16h5M15 8l4 4-4 4M19 12H9',
    lock: 'M6 11h12v9H6zM9 11V8a3 3 0 0 1 6 0v3',
    plus: 'M12 5v14M5 12h14',
    alert: 'M12 4l9 16H3zM12 10v4M12 17h.01',
    chat: 'M4 5h16v11H9l-5 4zM8 9h8M8 12h5'
  };

  // 左侧菜单树：分组 -> 页面。perm 对应后端的权限码
  var MENU = [
    { title: '概览', icon: 'grid', children: [
      { key: 'dashboard', perm: 'dashboard', title: '仪表盘', icon: 'grid' }] },
    { title: '内容管理', icon: 'folder', children: [
      { key: 'recipes', perm: 'recipe', title: '公开菜谱', icon: 'book', todo: 'pendingRecipes' },
      { key: 'reports', perm: 'report', title: '举报处理', icon: 'flag', todo: 'pendingReports' },
      { key: 'images', perm: 'image', title: '图片审核', icon: 'image', todo: 'reviewImages' },
      { key: 'meals', perm: 'meal', title: '饭局', icon: 'table' }] },
    { title: '用户管理', icon: 'users', children: [
      { key: 'users', perm: 'wx_user', title: '小程序用户', icon: 'users' },
      { key: 'feedbacks', perm: 'feedback', title: '意见反馈', icon: 'chat', todo: 'pendingFeedbacks' }] },
    { title: '系统管理', icon: 'settings', children: [
      { key: 'admins', perm: 'admin_user', title: '管理员', icon: 'shield' },
      { key: 'roles', perm: 'admin_role', title: '角色权限', icon: 'key' },
      { key: 'logs', perm: 'admin_log', title: '操作日志', icon: 'list' }] }
  ];

  var app = document.getElementById('app');
  var me = null;
  var todo = {};
  var collapsed = {};
  var state = {
    page: 1,
    filters: { reports: '0', recipes: '', images: 'REVIEW', meals: '', feedbacks: '0' },
    keyword: { recipes: '', users: '', meals: '', admins: '', logs: '' }
  };

  // ---------------- 基础工具 ----------------

  // 所有用户内容都通过 textContent 写入页面，不拼接 HTML，避免菜谱里的恶意脚本在后台执行
  function h(tag, attrs) {
    var el = document.createElement(tag);
    Object.keys(attrs || {}).forEach(function (k) {
      var v = attrs[k];
      if (v === null || v === undefined || v === false) return;
      if (k === 'class') el.className = v;
      else if (k.indexOf('on') === 0) el.addEventListener(k.slice(2), v);
      else el.setAttribute(k, v === true ? '' : v);
    });
    for (var i = 2; i < arguments.length; i++) append(el, arguments[i]);
    return el;
  }
  function append(el, child) {
    if (child === null || child === undefined || child === false) return;
    if (Array.isArray(child)) { child.forEach(function (c) { append(el, c); }); return; }
    el.appendChild(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  function icon(name, cls) {
    var ns = 'http://www.w3.org/2000/svg';
    var svg = document.createElementNS(ns, 'svg');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('class', 'icon' + (cls ? ' ' + cls : ''));
    svg.setAttribute('aria-hidden', 'true');
    var path = document.createElementNS(ns, 'path');
    path.setAttribute('d', ICONS[name]);
    svg.appendChild(path);
    return svg;
  }
  function tag(def) { return h('span', { class: 'tag ' + (def ? def[1] : '') }, def ? def[0] : '未知'); }
  // 图片地址来自用户提交的数据，只接受 http(s) 地址
  function isHttp(url) { return /^https?:\/\//.test(url || ''); }
  function image(url, cls) {
    return isHttp(url) ? h('img', { class: cls, src: url, alt: '', loading: 'lazy' }) : h('div', { class: cls });
  }
  // 没有图片时用"首字 + 底色"占位，配色规则和小程序一致：同一个名字在两边颜色相同
  var COVER_COLORS = [['#FFF0E8', '#F26B3A'], ['#FFF6DB', '#C98A00'], ['#E8F5EC', '#2E8B57'], ['#E9F1FB', '#3D6FB0'], ['#F6EAF7', '#9A4FA6'], ['#FDECEC', '#D64545']];
  function cover(url, name, cls) {
    if (isHttp(url)) return image(url, cls);
    var text = name || '?', sum = 0;
    for (var i = 0; i < text.length; i++) sum += text.charCodeAt(i);
    var color = COVER_COLORS[sum % COVER_COLORS.length];
    return h('div', { class: cls + ' thumb-placeholder', style: 'background:' + color[0] + ';color:' + color[1], title: '没有上传图片' }, text.slice(0, 1));
  }
  function toast(message) {
    var el = h('div', { class: 'toast', role: 'status' }, message);
    document.body.appendChild(el);
    setTimeout(function () { el.remove(); }, 2600);
  }
  function can(perm) { return me.permissions.indexOf('*') >= 0 || me.permissions.indexOf(perm) >= 0; }

  function api(method, path, body) {
    return fetch('/admin/api' + path, {
      method: method,
      headers: { 'Content-Type': 'application/json', 'X-Admin-Token': sessionStorage.getItem(TOKEN_KEY) || '' },
      body: body ? JSON.stringify(body) : undefined
    }).then(function (res) { return res.json(); }).then(function (json) {
      if (json.code === 0) return json.data;
      if (json.code === 401) { sessionStorage.removeItem(TOKEN_KEY); me = null; renderLogin(); }
      throw new Error(json.message || '请求失败');
    });
  }
  // 执行一个操作：成功后提示并刷新当前页
  function act(promise, okMessage) {
    return promise.then(function () { toast(okMessage); renderPage(); refreshTodo(); })
      .catch(function (e) { toast(e.message); });
  }

  // 通用弹窗。onOk 返回 Promise，成功后自动关闭；失败时把错误显示在弹窗里，不丢失已填内容
  function openModal(title, body, okText, onOk, danger) {
    var error = h('div', { class: 'error', role: 'alert' });
    var okBtn = h('button', { class: 'btn ' + (danger ? 'danger' : 'primary'), type: 'submit' }, okText || '确定');
    var mask = h('div', { class: 'mask', onmousedown: function (e) { if (e.target === mask) close(); } },
      h('form', { class: 'modal', role: 'dialog', 'aria-modal': 'true', 'aria-label': title, onsubmit: function (e) {
        e.preventDefault();
        var result;
        try { result = onOk(); } catch (err) { error.textContent = err.message; return; }
        okBtn.disabled = true;
        Promise.resolve(result).then(close).catch(function (err) { error.textContent = err.message; okBtn.disabled = false; });
      } },
        h('h2', {}, title), body, error,
        h('div', { class: 'foot' }, h('button', { class: 'btn', type: 'button', onclick: close }, '取消'), okBtn)));
    function close() { mask.remove(); document.removeEventListener('keydown', onKey); }
    function onKey(e) { if (e.key === 'Escape') close(); }
    document.addEventListener('keydown', onKey);
    document.body.appendChild(mask);
    var first = mask.querySelector('input, textarea, select');
    if (first) first.focus();
  }
  // 只用来查看内容的弹窗：比表单弹窗宽，只有一个"关闭"按钮
  function openView(title, body) {
    var closeBtn = h('button', { class: 'btn', type: 'button', onclick: close }, '关闭');
    var mask = h('div', { class: 'mask', onmousedown: function (e) { if (e.target === mask) close(); } },
      h('div', { class: 'modal wide', role: 'dialog', 'aria-modal': 'true', 'aria-label': title },
        h('h2', {}, title), body, h('div', { class: 'foot' }, closeBtn)));
    function close() { mask.remove(); document.removeEventListener('keydown', onKey); }
    function onKey(e) { if (e.key === 'Escape') close(); }
    document.addEventListener('keydown', onKey);
    document.body.appendChild(mask);
    // 把焦点放到关闭按钮上方便键盘操作，但不要因此把弹窗滚到底部
    closeBtn.focus({ preventScroll: true });
  }
  function confirmAction(title, message, okText, run, okMessage) {
    openModal(title, h('p', { class: 'muted' }, message), okText, function () {
      return run().then(function () { toast(okMessage); renderPage(); refreshTodo(); });
    }, true);
  }
  function field(label, input, hint) {
    return h('label', { class: 'field' }, h('span', {}, label), input, hint ? h('div', { class: 'hint' }, hint) : null);
  }

  // ---------------- 登录 ----------------

  function renderLogin() {
    var user = h('input', { type: 'text', autocomplete: 'username', required: true });
    var pass = h('input', { type: 'password', autocomplete: 'current-password', required: true });
    var error = h('div', { class: 'error', role: 'alert' });
    app.replaceChildren(h('div', { class: 'login-page' },
      h('form', { class: 'login', onsubmit: function (e) {
        e.preventDefault();
        api('POST', '/login', { username: user.value, password: pass.value })
          .then(function (token) { sessionStorage.setItem(TOKEN_KEY, token); boot(); })
          .catch(function (err) { error.textContent = err.message; });
      } },
        h('div', { class: 'brand' }, h('div', { class: 'logo' }, icon('bowl')),
          h('div', {}, h('h1', {}, '今儿吃了嘛'), h('div', { class: 'sub' }, '管理后台'))),
        field('账号', user), field('密码', pass), error,
        h('button', { class: 'btn primary', type: 'submit' }, '登录'))));
    user.focus();
  }

  // ---------------- 主框架 ----------------

  function visibleMenu() {
    return MENU.map(function (g) {
      return { title: g.title, icon: g.icon, children: g.children.filter(function (c) { return can(c.perm); }) };
    }).filter(function (g) { return g.children.length; });
  }
  function findPage(key) {
    var found = null;
    visibleMenu().forEach(function (g) { g.children.forEach(function (c) { if (c.key === key) found = { group: g, page: c }; }); });
    return found;
  }
  function currentKey() { return location.hash.replace(/^#\/?/, ''); }
  function go(key) {
    if (currentKey() === key) { state.page = 1; renderShell(); } else { location.hash = '#/' + key; }
  }

  function boot() {
    if (!sessionStorage.getItem(TOKEN_KEY)) { renderLogin(); return; }
    api('GET', '/me').then(function (data) { me = data; renderShell(); refreshTodo(); }).catch(function () {});
  }

  function refreshTodo() {
    if (!me || !can('dashboard')) return;
    api('GET', '/dashboard').then(function (d) { todo = d.stats; renderNav(); }).catch(function () {});
  }

  var navBox, pageBox;

  function renderNav() {
    if (!navBox) return;
    var active = currentKey();
    navBox.replaceChildren.apply(navBox, visibleMenu().map(function (g) {
      var isCollapsed = !!collapsed[g.title];
      return h('div', {},
        h('button', { class: 'nav-group' + (isCollapsed ? ' collapsed' : ''), 'aria-expanded': String(!isCollapsed),
          onclick: function () { collapsed[g.title] = !isCollapsed; renderNav(); } },
          icon(g.icon), h('span', { class: 'grow' }, g.title), icon('chevron', 'chevron')),
        isCollapsed ? null : h('div', { class: 'nav-children' }, g.children.map(function (c) {
          var n = c.todo ? todo[c.todo] : 0;
          return h('button', { class: 'nav-item' + (c.key === active ? ' active' : ''), 'aria-current': c.key === active ? 'page' : null,
            onclick: function () { go(c.key); } },
            icon(c.icon), h('span', { class: 'grow' }, c.title), n > 0 ? h('span', { class: 'count', title: '待处理' }, n) : null);
        })));
    }));
  }

  function renderShell() {
    var menu = visibleMenu();
    if (!menu.length) {
      app.replaceChildren(h('div', { class: 'login-page' }, h('div', { class: 'login' },
        h('p', {}, '你的账号还没有分配任何权限，请联系超级管理员。'),
        h('button', { class: 'btn', onclick: logout }, '退出登录'))));
      return;
    }
    var current = findPage(currentKey());
    if (!current) { location.hash = '#/' + menu[0].children[0].key; return; }

    navBox = h('nav', { class: 'nav', 'aria-label': '功能菜单' });
    pageBox = h('div', { class: 'content' });
    app.replaceChildren(h('div', { class: 'layout' },
      h('aside', { class: 'side' },
        h('div', { class: 'brand' }, h('div', { class: 'logo' }, icon('bowl')), '今儿吃了嘛'),
        navBox),
      h('div', { class: 'main' },
        h('header', { class: 'topbar' },
          h('div', { class: 'crumb' }, current.group.title, ' / ', h('strong', {}, current.page.title)),
          h('div', { class: 'me' },
            h('div', { class: 'who' }, h('div', {}, me.nickname), h('small', {}, me.roleNames.join('、') || '未分配角色')),
            h('button', { class: 'btn', onclick: openPasswordModal }, icon('lock'), '修改密码'),
            h('button', { class: 'btn', onclick: logout }, icon('logout'), '退出'))),
        me.passwordChanged ? null : h('div', { class: 'banner', role: 'alert' }, icon('alert'),
          h('span', { class: 'grow' }, '你还在使用初始密码，任何知道初始密码的人都能登录这个账号，请尽快修改。'),
          h('button', { class: 'btn small', onclick: openPasswordModal }, '现在修改')),
        pageBox)));
    renderNav();
    renderPage();
  }

  function renderPage() {
    var current = findPage(currentKey());
    if (!current || !pageBox) return;
    pageBox.replaceChildren(h('div', { class: 'panel' }, h('div', { class: 'empty' }, '加载中…')));
    PAGES[current.page.key](pageBox);
  }

  function logout() {
    api('POST', '/logout').catch(function () {}).then(function () { sessionStorage.removeItem(TOKEN_KEY); me = null; renderLogin(); });
  }

  function openPasswordModal() {
    var oldPass = h('input', { type: 'password', autocomplete: 'current-password', required: true });
    var newPass = h('input', { type: 'password', autocomplete: 'new-password', required: true, minlength: 6, maxlength: 64 });
    var again = h('input', { type: 'password', autocomplete: 'new-password', required: true });
    openModal('修改密码', [field('当前密码', oldPass), field('新密码', newPass, '6 到 64 位，建议同时包含字母和数字'), field('再输一次新密码', again)], '保存', function () {
      if (newPass.value !== again.value) throw new Error('两次输入的新密码不一致');
      return api('POST', '/password', { oldPassword: oldPass.value, newPassword: newPass.value }).then(function () {
        me.passwordChanged = true; toast('密码已修改'); renderShell();
      });
    });
  }

  // ---------------- 列表页通用部件 ----------------

  function select(key, options) {
    var el = h('select', { 'aria-label': '筛选', onchange: function () { state.filters[key] = el.value; state.page = 1; renderPage(); } },
      options.map(function (o) { return h('option', { value: o[0], selected: state.filters[key] === o[0] }, o[1]); }));
    return el;
  }
  function search(key, placeholder) {
    var input = h('input', { type: 'search', placeholder: placeholder, value: state.keyword[key], 'aria-label': placeholder });
    return h('form', { onsubmit: function (e) { e.preventDefault(); state.keyword[key] = input.value.trim(); state.page = 1; renderPage(); } },
      input, h('button', { class: 'btn', type: 'submit' }, '搜索'));
  }
  function table(headers, rows, emptyText) {
    if (!rows.length) return h('div', { class: 'empty' }, emptyText);
    return h('div', { class: 'table-wrap' }, h('table', {},
      h('thead', {}, h('tr', {}, headers.map(function (t) {
        return Array.isArray(t) ? h('th', { class: t[1] }, t[0]) : h('th', {}, t);
      }))),
      h('tbody', {}, rows)));
  }
  function pager(total) {
    var pages = Math.max(1, Math.ceil(total / PAGE_SIZE));
    return h('div', { class: 'pager' }, '共 ' + total + ' 条',
      h('button', { class: 'btn small', disabled: state.page <= 1, onclick: function () { state.page--; renderPage(); } }, '上一页'),
      state.page + ' / ' + pages,
      h('button', { class: 'btn small', disabled: state.page >= pages, onclick: function () { state.page++; renderPage(); } }, '下一页'));
  }
  function showList(box, toolbar, promise, build) {
    promise.then(function (data) {
      box.replaceChildren(h('div', { class: 'panel' }, toolbar, build(data.list), pager(data.total)));
    }).catch(function (e) {
      box.replaceChildren(h('div', { class: 'panel' }, toolbar, h('div', { class: 'empty' }, e.message)));
    });
  }
  function query(params) {
    var parts = ['page=' + state.page];
    Object.keys(params).forEach(function (k) { if (params[k] !== '' && params[k] != null) parts.push(k + '=' + encodeURIComponent(params[k])); });
    return '?' + parts.join('&');
  }
  function openTakedown(path, name) {
    var reason = h('textarea', { rows: 3, required: true, maxlength: 200 }, '内容不符合社区规范');
    openModal('下架「' + name + '」', field('下架原因', reason, '原因会展示给作者'), '下架', function () {
      return api('POST', path, { reason: reason.value.trim() }).then(function () { toast('已下架'); renderPage(); refreshTodo(); });
    }, true);
  }

  var PAGES = {};

  // ---------------- 仪表盘 ----------------
  PAGES.dashboard = function (box) {
    api('GET', '/dashboard').then(function (d) {
      var s = d.stats;
      todo = s; renderNav();
      var cards = [
        ['待处理举报', s.pendingReports, 'flag', 'reports', true], ['待审核菜谱', s.pendingRecipes, 'book', 'recipes', true],
        ['待复核图片', s.reviewImages, 'image', 'images', true], ['待处理反馈', s.pendingFeedbacks, 'chat', 'feedbacks', true],
        ['广场菜谱', s.publicRecipes, 'book', 'recipes', false],
        ['小程序用户', s.users, 'users', 'users', false], ['饭局', s.meals, 'table', 'meals', false]];
      box.replaceChildren(
        h('div', { class: 'stats' }, cards.map(function (c) {
          var target = findPage(c[3]);
          return h('button', { class: 'stat' + (c[4] && c[1] > 0 ? ' todo' : ''), disabled: !target,
            onclick: function () { if (c[3] === 'recipes') state.filters.recipes = c[4] ? '1' : '0'; go(c[3]); } },
            h('div', { class: 'ico' }, icon(c[2])),
            h('div', {}, h('div', { class: 'num' }, c[1]), h('div', { class: 'label' }, c[0])));
        })),
        trendPanel(d.trend));
    }).catch(function (e) { box.replaceChildren(h('div', { class: 'panel' }, h('div', { class: 'empty' }, e.message))); });
  };

  // ---------------- 趋势图 ----------------

  // 两条序列的固定配色：已用色弱模拟校验过可区分。颜色跟着序列走，不随数据变化
  var SERIES = [
    { key: 'users', name: '新增用户', color: '#257de0' },
    { key: 'recipes', name: '新增菜谱', color: '#f47230' }
  ];
  var showTrendTable = false;

  function svgEl(tag, attrs) {
    var el = document.createElementNS('http://www.w3.org/2000/svg', tag);
    Object.keys(attrs || {}).forEach(function (k) { el.setAttribute(k, attrs[k]); });
    for (var i = 2; i < arguments.length; i++) if (arguments[i] != null) el.appendChild(arguments[i] instanceof Node ? arguments[i] : document.createTextNode(String(arguments[i])));
    return el;
  }

  // 纵轴刻度取整数：数量不会出现小数，刻度间隔从 1、2、5、10… 里选，最多 5 格
  function niceScale(max) {
    var steps = [1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000];
    var step = steps[steps.length - 1];
    for (var i = 0; i < steps.length; i++) { if (max / steps[i] <= 5) { step = steps[i]; break; } }
    var top = Math.max(step, Math.ceil(max / step) * step);
    var ticks = [];
    for (var v = 0; v <= top; v += step) ticks.push(v);
    return { top: top, ticks: ticks };
  }

  function trendPanel(trend) {
    var body = h('div', { class: 'chart-body' });
    var toggle = h('button', { class: 'btn small', onclick: function () { showTrendTable = !showTrendTable; draw(); } });
    var legend = h('div', { class: 'legend' }, SERIES.map(function (sr) {
      return h('span', { class: 'legend-item' }, h('span', { class: 'legend-key', style: 'background:' + sr.color }), sr.name);
    }));
    var panel = h('div', { class: 'panel' },
      h('div', { class: 'chart-head' }, h('h2', { class: 'section-title' }, '最近 7 天新增'), legend, h('div', { class: 'grow' }), toggle), body);

    function draw() {
      toggle.textContent = showTrendTable ? '看图表' : '看表格';
      legend.hidden = showTrendTable;
      if (showTrendTable) {
        body.replaceChildren(table(['日期', ['新增用户', 'num'], ['新增菜谱', 'num']], trend.slice().reverse().map(function (t) {
          return h('tr', {}, h('td', {}, t.date), h('td', { class: 'num' }, t.users), h('td', { class: 'num' }, t.recipes));
        }), '暂无数据'));
      } else {
        body.replaceChildren(trendChart(trend, body.clientWidth || 800));
      }
    }
    // 图表宽度取决于容器，要等面板挂到页面上才能量出来；窗口变化时重画
    requestAnimationFrame(draw);
    var timer;
    window.addEventListener('resize', function onResize() {
      if (!document.body.contains(panel)) { window.removeEventListener('resize', onResize); return; }
      clearTimeout(timer); timer = setTimeout(draw, 150);
    });
    return panel;
  }

  function trendChart(trend, width) {
    var height = 280, left = 44, right = 96, top = 16, bottom = 34;
    var plotW = Math.max(120, width - left - right), plotH = height - top - bottom;
    var max = 0;
    trend.forEach(function (t) { SERIES.forEach(function (sr) { max = Math.max(max, t[sr.key]); }); });
    var scale = niceScale(max);
    var x = function (i) { return left + (trend.length > 1 ? plotW * i / (trend.length - 1) : plotW / 2); };
    var y = function (v) { return top + plotH - plotH * v / scale.top; };

    var svg = svgEl('svg', { width: width, height: height, viewBox: '0 0 ' + width + ' ' + height, role: 'img',
      'aria-label': '最近 7 天每天的新增用户数和新增菜谱数折线图，具体数值可切换到表格查看' });

    // 横向网格线和纵轴刻度：细、浅，不抢数据的注意力
    scale.ticks.forEach(function (v) {
      svg.appendChild(svgEl('line', { x1: left, x2: left + plotW, y1: y(v), y2: y(v), class: v === 0 ? 'axis' : 'grid' }));
      svg.appendChild(svgEl('text', { x: left - 10, y: y(v) + 4, 'text-anchor': 'end', class: 'tick' }, v));
    });
    trend.forEach(function (t, i) {
      svg.appendChild(svgEl('text', { x: x(i), y: height - 10, 'text-anchor': 'middle', class: 'tick' }, t.date));
    });

    // 跟随指针的竖线，先放进去，保证在折线下面
    var cross = svgEl('line', { y1: top, y2: top + plotH, class: 'cross', visibility: 'hidden' });
    svg.appendChild(cross);

    // 折线和数据点。数据点外面留一圈白边，两条线重合时也能分清
    var dots = [];
    SERIES.forEach(function (sr) {
      var points = trend.map(function (t, i) { return x(i) + ',' + y(t[sr.key]); }).join(' ');
      svg.appendChild(svgEl('polyline', { points: points, fill: 'none', stroke: sr.color, 'stroke-width': 2, 'stroke-linejoin': 'round', 'stroke-linecap': 'round' }));
      trend.forEach(function (t, i) {
        var dot = svgEl('circle', { cx: x(i), cy: y(t[sr.key]), r: 4, fill: sr.color, stroke: '#fff', 'stroke-width': 2 });
        svg.appendChild(dot); dots.push({ el: dot, index: i });
      });
    });

    // 线尾直接标注序列名和最新值；两个标注挨得太近时上下错开
    var last = trend[trend.length - 1];
    var labels = SERIES.map(function (sr) { return { sr: sr, value: last[sr.key], y: y(last[sr.key]) }; })
      .sort(function (a, b) { return a.y - b.y; });
    if (labels.length === 2 && labels[1].y - labels[0].y < 18) {
      var mid = (labels[0].y + labels[1].y) / 2;
      labels[0].y = mid - 9; labels[1].y = mid + 9;
    }
    labels.forEach(function (l) {
      svg.appendChild(svgEl('text', { x: left + plotW + 12, y: l.y + 4, class: 'end-label' }, l.sr.name + ' ' + l.value));
    });

    // 悬停提示：指针只需要对准某一天，不必对准线；一次列出当天两条序列的数值
    var tip = h('div', { class: 'chart-tip', hidden: true });
    var wrap = h('div', { class: 'chart-wrap' }, svg, tip);
    function show(i) {
      cross.setAttribute('x1', x(i)); cross.setAttribute('x2', x(i)); cross.setAttribute('visibility', 'visible');
      dots.forEach(function (d) { d.el.setAttribute('r', d.index === i ? 6 : 4); });
      tip.replaceChildren();
      append(tip, [h('div', { class: 'tip-date' }, trend[i].date), SERIES.map(function (sr) {
        return h('div', { class: 'tip-row' }, h('span', { class: 'legend-key', style: 'background:' + sr.color }),
          h('strong', {}, trend[i][sr.key]), h('span', { class: 'muted' }, sr.name));
      })]);
      tip.hidden = false;
      // 提示框默认在竖线右侧，靠近右边缘时翻到左侧，避免被裁掉
      var tipW = tip.offsetWidth;
      tip.style.left = (x(i) + 14 + tipW > width ? x(i) - 14 - tipW : x(i) + 14) + 'px';
      tip.style.top = top + 'px';
    }
    function hide() {
      cross.setAttribute('visibility', 'hidden'); tip.hidden = true;
      dots.forEach(function (d) { d.el.setAttribute('r', 4); });
    }
    // 每一天一块透明的感应区，鼠标悬停和键盘 Tab 聚焦都能看到当天的数值
    var band = trend.length > 1 ? plotW / (trend.length - 1) : plotW;
    trend.forEach(function (t, i) {
      var hit = svgEl('rect', { x: x(i) - band / 2, y: top, width: band, height: plotH, fill: 'transparent', tabindex: 0, class: 'hit',
        'aria-label': t.date + '：' + SERIES.map(function (sr) { return sr.name + ' ' + t[sr.key]; }).join('，') });
      hit.addEventListener('pointerenter', function () { show(i); });
      hit.addEventListener('focus', function () { show(i); });
      hit.addEventListener('blur', hide);
      svg.appendChild(hit);
    });
    svg.addEventListener('pointerleave', hide);
    return wrap;
  }

  // ---------------- 公开菜谱 ----------------
  // 可以点开看原图的小图。地址不是 http(s) 的不渲染，原因同 image()
  function photo(url) {
    return isHttp(url) ? h('a', { href: url, target: '_blank', rel: 'noopener noreferrer', title: '点开看原图' }, image(url, 'photo')) : null;
  }
  // 详情弹窗：把一道公开菜谱的全部信息摆出来，审核时不用再去小程序里找
  function openRecipeDetail(r) {
    var ingredients = [], steps = [], images = [], broken = false;
    try {
      ingredients = JSON.parse(r.ingredients || '[]');
      steps = JSON.parse(r.steps || '[]');
      images = JSON.parse(r.images || '[]');
    } catch (e) { broken = true; }
    // 支持多张成品图之前保存的菜谱只有封面
    if (!images.length && r.coverUrl) images = [r.coverUrl];
    var mealTypes = (r.mealTypes || '').split(',').filter(function (m) { return m; });
    var rows = [
      ['分类', r.category],
      ['适合哪一餐', mealTypes.length ? mealTypes.join('、') : '未标注'],
      ['作者', r.authorName + '（ID ' + r.authorId + '）'],
      ['状态', [tag(AUDIT[r.auditStatus]), r.auditRemark ? '下架原因：' + r.auditRemark : null]],
      ['被收录 / 被收藏', (r.forkCount || 0) + ' 次 / ' + (r.favoriteCount || 0) + ' 次'],
      ['待处理举报', r.pendingReports > 0 ? h('span', { class: 'tag red' }, r.pendingReports + ' 条') : '没有'],
      r.sourceAuthor ? ['改编自', r.sourceAuthor + ' 的菜谱'] : null,
      ['创建时间', r.createTime],
      ['最近修改', r.updateTime]
    ].filter(function (row) { return row; });
    var body = h('div', { class: 'recipe-detail' },
      h('h3', {}, '成品图（' + images.length + ' 张，第一张是封面）'),
      images.length ? h('div', { class: 'photos' }, images.map(photo)) : h('div', { class: 'muted' }, '没有上传成品图'),
      // 视频没有机器审核，带视频的菜谱公开前要在这里看一遍。地址不是 http(s) 的不渲染，原因同 image()
      isHttp(r.videoUrl) ? [h('h3', {}, '视频（需要人工看一遍）'), h('video', { class: 'video', src: r.videoUrl, controls: true, preload: 'metadata' })] : null,
      h('h3', {}, '基本信息'),
      h('dl', { class: 'kv' }, rows.map(function (row) { return [h('dt', {}, row[0]), h('dd', {}, row[1])]; })),
      broken ? h('div', { class: 'error' }, '食材、步骤或图片的数据损坏，无法解析') : null,
      h('h3', {}, '食材（' + ingredients.length + ' 种）'),
      ingredients.length ? h('dl', { class: 'kv' }, ingredients.map(function (i) { return [h('dt', {}, i.name), h('dd', {}, i.amount || '未写用量')]; }))
        : h('div', { class: 'muted' }, '没有填写食材'),
      h('h3', {}, '做法（' + steps.length + ' 步）'),
      steps.length ? h('ol', { class: 'steps' }, steps.map(function (s) { return h('li', {}, s.text || '（这一步没有文字）', (s.images || (s.imageUrl ? [s.imageUrl] : [])).map(photo)); }))
        : h('div', { class: 'muted' }, '没有填写做法'),
      h('h3', {}, '备注'),
      h('div', { class: r.remark ? 'pre' : 'muted' }, r.remark || '没有备注'));
    openView(r.name, body);
  }
  PAGES.recipes = function (box) {
    var toolbar = h('div', { class: 'toolbar' },
      select('recipes', [['', '全部状态'], ['1', '待审核'], ['0', '正常'], ['2', '已下架']]),
      h('div', { class: 'grow' }), search('recipes', '按菜名搜索'));
    showList(box, toolbar, api('GET', '/recipes' + query({ auditStatus: state.filters.recipes, keyword: state.keyword.recipes })), function (list) {
      return table(['封面', '菜谱', '作者', '状态', '更新时间', '操作'], list.map(function (r) {
        return h('tr', {},
          h('td', {}, cover(r.coverUrl, r.name, 'thumb')),
          h('td', {}, h('strong', {}, r.name), ' ', h('span', { class: 'tag' }, r.category),
            r.videoUrl ? h('span', { class: 'tag orange' }, '带视频') : null,
            r.pendingReports > 0 ? h('span', { class: 'tag red' }, r.pendingReports + ' 条举报') : null),
          h('td', {}, r.authorName, h('div', { class: 'muted small' }, 'ID ' + r.authorId)),
          h('td', {}, tag(AUDIT[r.auditStatus]), r.auditRemark ? h('div', { class: 'muted small' }, r.auditRemark) : null),
          h('td', { class: 'muted' }, r.updateTime),
          h('td', { class: 'actions' },
            h('button', { class: 'btn small', onclick: function () { openRecipeDetail(r); } }, '详情'),
            r.auditStatus !== 0 ? h('button', { class: 'btn small ok', onclick: function () { act(api('POST', '/recipes/' + r.id + '/approve'), '已通过'); } }, r.auditStatus === 1 ? '通过' : '恢复上架') : null,
            r.auditStatus !== 2 ? h('button', { class: 'btn small danger', onclick: function () { openTakedown('/recipes/' + r.id + '/takedown', r.name); } }, '下架') : null));
      }), '没有符合条件的菜谱');
    });
  };

  // ---------------- 举报处理 ----------------
  PAGES.reports = function (box) {
    var toolbar = h('div', { class: 'toolbar' }, select('reports', [['0', '待处理'], ['1', '已处理'], ['', '全部']]));
    showList(box, toolbar, api('GET', '/reports' + query({ status: state.filters.reports })), function (list) {
      return table(['时间', '被举报的菜谱', '举报原因', '举报人', '状态', '操作'], list.map(function (r) {
        var deleted = r.recipeName === null;
        return h('tr', {},
          h('td', { class: 'muted' }, r.createTime),
          h('td', {}, deleted ? h('span', { class: 'muted' }, '作者已删除') : [
            can('recipe') ? h('button', { class: 'link', onclick: function () { state.filters.recipes = ''; state.keyword.recipes = r.recipeName; go('recipes'); } }, r.recipeName) : r.recipeName,
            ' ', tag(AUDIT[r.recipeAuditStatus])]),
          h('td', {}, r.reason),
          h('td', {}, r.reporterName),
          h('td', {}, tag(r.status === 0 ? ['待处理', 'orange'] : ['已处理', ''])),
          h('td', { class: 'actions' }, r.status === 0 ? [
            !deleted && r.recipeAuditStatus !== 2 ? h('button', { class: 'btn small danger', onclick: function () { openTakedown('/reports/recipes/' + r.recipeId + '/takedown', r.recipeName); } }, '下架菜谱') : null,
            h('button', { class: 'btn small', onclick: function () { act(api('POST', '/reports/' + r.id + '/dismiss'), '已忽略'); } }, '忽略')
          ] : null));
      }), '没有举报');
    });
  };

  // ---------------- 意见反馈 ----------------
  PAGES.feedbacks = function (box) {
    var toolbar = h('div', { class: 'toolbar' }, select('feedbacks', [['0', '待处理'], ['1', '已处理'], ['', '全部']]));
    showList(box, toolbar, api('GET', '/feedbacks' + query({ status: state.filters.feedbacks })), function (list) {
      return table(['时间', '反馈内容', '截图', '提交人', '联系方式', '状态', '操作'], list.map(function (f) {
        return h('tr', {},
          h('td', { class: 'muted' }, f.createTime),
          h('td', { class: 'feedback-content' }, f.content),
          h('td', {}, f.images.length ? h('div', { class: 'feedback-photos' }, f.images.map(function (url) {
            return isHttp(url) ? h('a', { href: url, target: '_blank', rel: 'noopener noreferrer', title: '点开看原图' }, image(url, 'thumb big-thumb')) : null;
          })) : h('span', { class: 'muted' }, '无')),
          h('td', {}, f.userName, h('div', { class: 'muted small' }, 'ID ' + f.userId)),
          h('td', {}, f.contact || h('span', { class: 'muted' }, '没留')),
          h('td', {}, tag(f.status === 0 ? ['待处理', 'orange'] : ['已处理', ''])),
          h('td', { class: 'actions' }, f.status === 0
            ? h('button', { class: 'btn small ok', onclick: function () { act(api('POST', '/feedbacks/' + f.id + '/handle'), '已标为已处理'); } }, '标为已处理') : null));
      }), '没有意见反馈');
    });
  };

  // ---------------- 图片审核 ----------------
  PAGES.images = function (box) {
    var toolbar = h('div', { class: 'toolbar' },
      select('images', [['REVIEW', '待复核'], ['PENDING', '检测中'], ['PASS', '通过'], ['RISKY', '违规已删'], ['DELETED', '已删除'], ['', '全部']]),
      h('span', { class: 'muted' }, '机器检测拿不准的图片会出现在"待复核"里。删除后，用到这张图的菜谱和头像都会显示为占位图。'));
    showList(box, toolbar, api('GET', '/images' + query({ status: state.filters.images })), function (list) {
      return table(['图片', '上传人', '上传时间', '状态', '操作'], list.map(function (i) {
        var gone = i.status === 'RISKY' || i.status === 'DELETED';
        return h('tr', {},
          h('td', {}, gone ? h('span', { class: 'muted' }, '文件已删除') : h('a', { href: isHttp(i.url) ? i.url : '#', target: '_blank', rel: 'noopener' }, image(i.url, 'thumb big-thumb'))),
          h('td', {}, i.userName, h('div', { class: 'muted small' }, 'ID ' + i.userId)),
          h('td', { class: 'muted' }, i.createTime),
          h('td', {}, tag(IMAGE[i.status])),
          h('td', { class: 'actions' }, gone ? null : [
            i.status !== 'PASS' ? h('button', { class: 'btn small ok', onclick: function () { act(api('POST', '/images/' + i.id + '/pass'), '已通过'); } }, '通过') : null,
            h('button', { class: 'btn small danger', onclick: function () {
              confirmAction('删除图片', '删除后无法恢复，用到这张图的菜谱和头像都会显示为占位图。', '删除', function () { return api('POST', '/images/' + i.id + '/delete'); }, '已删除');
            } }, '删除图片')]));
      }), '没有图片');
    });
  };

  // ---------------- 饭局 ----------------
  // 点菜清单弹窗：先看每道菜被点了几份、谁点的，再看每个人点了什么和口味备注
  function openMealDetail(id) {
    api('GET', '/meals/' + id).then(function (m) {
      var ordered = m.dishes.filter(function (d) { return d.totalQuantity > 0; });
      var untouched = m.dishes.filter(function (d) { return d.totalQuantity === 0; });
      var info = [
        ['状态', tag(MEAL[m.status])],
        m.standing ? ['类型', '常用菜单：长期有效，菜单是主人的全部菜谱，主人可以随时清空已点的菜'] : null,
        ['发起人', m.ownerName + '（ID ' + m.ownerId + '）'],
        m.mealTime ? ['用餐时间', m.mealTime] : null,
        m.remark ? ['说明', m.remark] : null,
        ['创建时间', m.createTime],
        ['合计', m.members.length + ' 人参与，菜单 ' + m.dishes.length + ' 道，点了 ' + ordered.length + ' 道共 ' + m.totalCount + ' 份']
      ].filter(function (row) { return row; });
      var body = h('div', { class: 'recipe-detail' },
        h('h3', {}, '饭局信息'),
        h('dl', { class: 'kv' }, info.map(function (row) { return [h('dt', {}, row[0]), h('dd', {}, row[1])]; })),
        h('h3', {}, '按菜品（' + ordered.length + ' 道被点）'),
        table(['菜品', ['份数', 'num'], '谁点的'], ordered.map(function (d) {
          return h('tr', {},
            h('td', {}, h('strong', {}, d.name), ' ', h('span', { class: 'tag' }, d.category)),
            h('td', { class: 'num' }, d.totalQuantity),
            h('td', {}, d.orderers.map(function (o) { return o.nickname + ' ×' + o.quantity; }).join('、')));
        }), '还没有人点菜'),
        untouched.length ? h('div', { class: 'muted small untouched' }, '菜单里没人点的：' + untouched.map(function (d) { return d.name; }).join('、')) : null,
        h('h3', {}, '按人（' + m.members.length + ' 人）'),
        table(['参与人', '点了什么', ['份数', 'num'], '口味备注', '加入时间'], m.members.map(function (u) {
          return h('tr', {},
            h('td', {}, u.nickname, u.owner ? h('span', { class: 'tag orange owner-tag' }, '发起人') : null, h('div', { class: 'muted small' }, 'ID ' + u.userId)),
            h('td', {}, u.dishes.length ? u.dishes.map(function (d) { return d.name + ' ×' + d.quantity; }).join('、') : h('span', { class: 'muted' }, '还没点')),
            h('td', { class: 'num' }, u.itemCount),
            h('td', {}, u.remark || h('span', { class: 'muted' }, '无')),
            h('td', { class: 'muted' }, u.joinTime));
        }), '没有参与人'));
      openView(m.title + ' · 点菜清单', body);
    }).catch(function (e) { toast(e.message); });
  }
  PAGES.meals = function (box) {
    var toolbar = h('div', { class: 'toolbar' },
      select('meals', [['', '全部状态'], ['OPEN', '点菜中'], ['CLOSED', '已结束'], ['DISSOLVED', '已解散']]),
      h('span', { class: 'muted' }, '饭局是用户之间的私下活动，这里只供查看。'), h('div', { class: 'grow' }), search('meals', '按饭局名称搜索'));
    showList(box, toolbar, api('GET', '/meals' + query({ status: state.filters.meals, keyword: state.keyword.meals })), function (list) {
      return table(['饭局', '发起人', ['参与人数', 'num'], ['已点份数', 'num'], '状态', '创建时间', '操作'], list.map(function (m) {
        return h('tr', {},
          h('td', {}, h('strong', {}, m.title), m.standing ? h('span', { class: 'tag green owner-tag' }, '长期有效') : null,
            m.mealTime ? h('div', { class: 'muted small' }, m.mealTime) : null, m.remark ? h('div', { class: 'muted small' }, m.remark) : null),
          h('td', {}, m.ownerName, h('div', { class: 'muted small' }, 'ID ' + m.ownerId)),
          h('td', { class: 'num' }, m.memberCount), h('td', { class: 'num' }, m.totalCount),
          h('td', {}, tag(MEAL[m.status])),
          h('td', { class: 'muted' }, m.createTime),
          h('td', { class: 'actions' }, h('button', { class: 'btn small', onclick: function () { openMealDetail(m.id); } }, '点菜清单')));
      }), '没有饭局');
    });
  };

  // ---------------- 小程序用户 ----------------
  PAGES.users = function (box) {
    var toolbar = h('div', { class: 'toolbar' }, h('div', { class: 'grow' }), search('users', '按昵称搜索'));
    showList(box, toolbar, api('GET', '/users' + query({ keyword: state.keyword.users })), function (list) {
      return table(['头像', '昵称', ['公开菜谱', 'num'], '注册时间', '状态', '操作'], list.map(function (u) {
        var banned = u.status === 1;
        return h('tr', {},
          h('td', {}, cover(u.avatarUrl, u.nickname, 'thumb')),
          h('td', {}, u.nickname, h('div', { class: 'muted small' }, 'ID ' + u.id)),
          h('td', { class: 'num' }, u.publicRecipes),
          h('td', { class: 'muted' }, u.createTime),
          h('td', {}, tag(banned ? ['已限制公开', 'red'] : ['正常', 'green'])),
          h('td', { class: 'actions' }, banned
            ? h('button', { class: 'btn small ok', onclick: function () { act(api('POST', '/users/' + u.id + '/unban'), '已解除限制'); } }, '解除限制')
            : h('button', { class: 'btn small danger', onclick: function () {
                confirmAction('限制「' + u.nickname + '」公开菜谱', '他已公开的菜谱会全部下架，之后也不能再公开；但仍能正常使用自己的菜谱和饭局。', '限制', function () { return api('POST', '/users/' + u.id + '/ban'); }, '已限制');
              } }, '限制公开')));
      }), '没有用户');
    });
  };

  // ---------------- 管理员 ----------------
  function openAdminModal(admin, roles) {
    var editing = !!admin;
    var username = h('input', { type: 'text', required: true, value: editing ? admin.username : '', disabled: editing, pattern: '[a-zA-Z0-9_]{3,20}', autocomplete: 'off' });
    var nickname = h('input', { type: 'text', required: true, maxlength: 20, value: editing ? admin.nickname : '' });
    var status = h('select', { disabled: editing && admin.builtin }, h('option', { value: '1' }, '启用'), h('option', { value: '0', selected: editing && admin.status === 0 }, '停用'));
    var checks = roles.map(function (r) {
      var box = h('input', { type: 'checkbox', value: r.id, checked: editing && admin.roleIds.indexOf(r.id) >= 0, disabled: editing && admin.builtin });
      return { box: box, el: h('label', { class: 'check' }, box, r.name) };
    });
    openModal(editing ? '编辑管理员' : '新增管理员', [
      field('账号', username, editing ? '账号创建后不能修改' : '3 到 20 位的字母、数字或下划线。初始密码为 123456，对方首次登录后会被提示修改'),
      field('姓名', nickname),
      h('div', { class: 'field' }, h('span', {}, '角色'), checks.map(function (c) { return c.el; }),
        editing && admin.builtin ? h('div', { class: 'hint' }, '内置的超级管理员不能更改角色和状态') : null),
      field('状态', status)
    ], '保存', function () {
      var roleIds = checks.filter(function (c) { return c.box.checked; }).map(function (c) { return Number(c.box.value); });
      if (!roleIds.length) throw new Error('至少分配一个角色');
      return api('POST', '/system/admins', { id: editing ? admin.id : null, username: username.value.trim(), nickname: nickname.value.trim(), roleIds: roleIds, status: Number(status.value) })
        .then(function () { toast('已保存'); renderPage(); });
    });
  }
  PAGES.admins = function (box) {
    var rolesPromise = api('GET', '/system/roles');
    var toolbar = h('div', { class: 'toolbar' },
      h('button', { class: 'btn primary', onclick: function () { rolesPromise.then(function (roles) { openAdminModal(null, roles); }); } }, icon('plus'), '新增管理员'),
      h('div', { class: 'grow' }), search('admins', '按账号或姓名搜索'));
    showList(box, toolbar, api('GET', '/system/admins' + query({ keyword: state.keyword.admins })), function (list) {
      return table(['账号', '姓名', '角色', '状态', '最近登录', '操作'], list.map(function (a) {
        return h('tr', {},
          h('td', {}, h('strong', {}, a.username), a.builtin ? h('div', {}, h('span', { class: 'tag' }, '内置')) : null),
          h('td', {}, a.nickname),
          h('td', {}, a.roleNames.length ? a.roleNames.map(function (n) { return h('span', { class: 'tag orange' }, n); }) : h('span', { class: 'muted' }, '未分配')),
          h('td', {}, tag(a.status === 1 ? ['启用', 'green'] : ['停用', 'red']), a.passwordChanged === 0 ? h('span', { class: 'tag', title: '还没有修改过初始密码' }, '初始密码') : null),
          h('td', { class: 'muted' }, a.lastLoginTime || '从未登录'),
          h('td', { class: 'actions' },
            h('button', { class: 'btn small', onclick: function () { rolesPromise.then(function (roles) { openAdminModal(a, roles); }); } }, '编辑'),
            h('button', { class: 'btn small', onclick: function () {
              confirmAction('重置「' + a.username + '」的密码', '密码会被重置为 123456，对方在其他地方的登录会立即失效。', '重置', function () { return api('POST', '/system/admins/' + a.id + '/reset-password'); }, '已重置为 123456');
            } }, '重置密码'),
            a.builtin || a.id === me.id ? null : h('button', { class: 'btn small danger', onclick: function () {
              confirmAction('删除管理员「' + a.username + '」', '删除后这个账号将无法登录，且无法恢复。', '删除', function () { return api('POST', '/system/admins/' + a.id + '/delete'); }, '已删除');
            } }, '删除')));
      }), '没有管理员');
    });
  };

  // ---------------- 角色权限 ----------------
  function permTitle(code) {
    var title = code;
    MENU.forEach(function (g) { g.children.forEach(function (c) { if (c.perm === code) title = c.title; }); });
    return title;
  }
  function openRoleModal(role) {
    var name = h('input', { type: 'text', required: true, maxlength: 20, value: role ? role.name : '' });
    var remark = h('input', { type: 'text', maxlength: 100, value: role && role.remark ? role.remark : '' });
    var checks = [];
    var groups = MENU.map(function (g) {
      return h('div', { class: 'perm-group' }, h('div', { class: 'title' }, g.title), g.children.map(function (c) {
        var box = h('input', { type: 'checkbox', value: c.perm, checked: !!role && role.permissions.indexOf(c.perm) >= 0 });
        checks.push(box);
        return h('label', { class: 'check' }, box, c.title);
      }));
    });
    openModal(role ? '编辑角色' : '新增角色', [
      field('角色名称', name), field('说明', remark),
      h('div', { class: 'field' }, h('span', {}, '可以使用的功能'), groups,
        h('div', { class: 'hint' }, '拥有"管理员"或"角色权限"的人可以给自己分配任意权限，请只授予信任的人'))
    ], '保存', function () {
      var permissions = checks.filter(function (b) { return b.checked; }).map(function (b) { return b.value; });
      if (!permissions.length) throw new Error('至少勾选一项功能');
      return api('POST', '/system/roles', { id: role ? role.id : null, name: name.value.trim(), remark: remark.value.trim(), permissions: permissions })
        .then(function () { toast('已保存'); renderPage(); });
    });
  }
  PAGES.roles = function (box) {
    var toolbar = h('div', { class: 'toolbar' },
      h('button', { class: 'btn primary', onclick: function () { openRoleModal(null); } }, icon('plus'), '新增角色'),
      h('span', { class: 'muted' }, '修改角色的权限后立即生效，相关管理员不需要重新登录。'));
    api('GET', '/system/roles').then(function (roles) {
      box.replaceChildren(h('div', { class: 'panel' }, toolbar, table(['角色', '可以使用的功能', ['使用人数', 'num'], '操作'], roles.map(function (r) {
        var isSuper = r.permissions.indexOf('*') >= 0;
        return h('tr', {},
          h('td', {}, h('strong', {}, r.name), r.builtin ? h('div', {}, h('span', { class: 'tag' }, '内置')) : null, r.remark ? h('div', { class: 'muted small' }, r.remark) : null),
          h('td', {}, isSuper ? h('span', { class: 'tag orange' }, '全部功能') : r.permissions.map(function (p) { return h('span', { class: 'tag' }, permTitle(p)); })),
          h('td', { class: 'num' }, r.adminCount),
          h('td', { class: 'actions' }, isSuper ? h('span', { class: 'muted' }, '不可修改') : [
            h('button', { class: 'btn small', onclick: function () { openRoleModal(r); } }, '编辑'),
            r.builtin ? null : h('button', { class: 'btn small danger', onclick: function () {
              confirmAction('删除角色「' + r.name + '」', '删除后无法恢复。还有管理员在使用的角色不能删除。', '删除', function () { return api('POST', '/system/roles/' + r.id + '/delete'); }, '已删除');
            } }, '删除')]));
      }), '没有角色')));
    }).catch(function (e) { box.replaceChildren(h('div', { class: 'panel' }, toolbar, h('div', { class: 'empty' }, e.message))); });
  };

  // ---------------- 操作日志 ----------------
  PAGES.logs = function (box) {
    var toolbar = h('div', { class: 'toolbar' }, h('div', { class: 'grow' }), search('logs', '按操作人、操作或内容搜索'));
    showList(box, toolbar, api('GET', '/system/logs' + query({ keyword: state.keyword.logs })), function (list) {
      return table(['时间', '操作人', '操作', '内容', 'IP'], list.map(function (l) {
        return h('tr', {}, h('td', { class: 'muted' }, l.createTime), h('td', {}, l.adminName), h('td', {}, l.action),
          h('td', {}, l.detail || ''), h('td', { class: 'muted' }, l.ip || ''));
      }), '没有日志');
    });
  };

  window.addEventListener('hashchange', function () { if (me) { state.page = 1; renderShell(); } });
  boot();
})();
