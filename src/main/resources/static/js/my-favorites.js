/**
 * 我的收藏列表页交互（U05）。
 */
(function () {
    'use strict';

    var items = [];
    var pageAlert = document.getElementById('pageAlert');
    var table = document.getElementById('favTable');
    var body = document.getElementById('favBody');
    var emptyState = document.getElementById('emptyState');

    function showAlert(message, type) {
        if (!message) { pageAlert.classList.add('d-none'); return; }
        pageAlert.className = 'alert alert-' + (type || 'info');
        pageAlert.textContent = message;
        pageAlert.classList.remove('d-none');
    }

    function handleError(err) {
        if (err && err.code === 401) {
            window.location.href = '/login?returnUrl=' + encodeURIComponent(window.location.pathname);
            return;
        }
        if (err && err.code === 403) { showAlert('无权操作', 'danger'); return; }
        if (err && err.code === 404) { showAlert('方案不存在或已被删除', 'warning'); return; }
        if (err && err.code >= 400 && err.code < 500) { showAlert('请求有误：' + (err.message || ''), 'danger'); return; }
        if (err && err.code >= 500) { showAlert('服务暂时不可用，请稍后重试', 'danger'); return; }
        showAlert('网络连接失败，请检查网络后重试', 'danger');
    }

    function request(url, options) {
        var opts = options || {};
        opts.credentials = 'same-origin';
        opts.headers = opts.headers || {};
        if (opts.body) { opts.headers['Content-Type'] = 'application/json'; }
        return fetch(url, opts).then(function (resp) {
            return resp.json().catch(function () { return null; }).then(function (json) {
                if (resp.status === 401) { throw { code: 401 }; }
                if (resp.status === 403) { throw { code: 403, message: (json && json.message) || '没有权限' }; }
                if (resp.status === 404) { throw { code: 404, message: (json && json.message) || '不存在' }; }
                if (!resp.ok) { throw { code: json ? json.code : resp.status, message: (json && json.message) || ('HTTP ' + resp.status) }; }
                if (!json || json.code !== 0) { throw { code: json ? json.code : 0, message: (json && json.message) || '操作失败' }; }
                return json.data;
            });
        });
    }

    function el(tag, cls, text) {
        var n = document.createElement(tag);
        if (cls) { n.className = cls; }
        if (text != null) { n.textContent = String(text); }
        return n;
    }

    function btn(label, cls, handler) {
        var b = document.createElement('button');
        b.type = 'button';
        b.className = 'btn btn-sm ' + cls;
        b.textContent = label;
        b.addEventListener('click', handler);
        return b;
    }

    function sourceLabel(source) {
        if (source === 'AI') { return 'AI 生成'; }
        if (source === 'PRESET') { return '预置方案'; }
        return '手工攒机';
    }

    function statusLabel(status) {
        if (status === 0) { return '草稿'; }
        if (status === 1) { return '公开'; }
        return '下架';
    }

    function fmt(v) { return v ? String(v).replace('T', ' ') : ''; }

    function render() {
        body.textContent = '';
        if (!items || items.length === 0) {
            table.classList.add('d-none');
            emptyState.classList.remove('d-none');
            return;
        }
        emptyState.classList.add('d-none');
        table.classList.remove('d-none');
        items.forEach(function (f) {
            var tr = document.createElement('tr');
            tr.appendChild(el('td', null, f.title + (f.accessible ? '' : '（不可访问）')));
            tr.appendChild(el('td', null, sourceLabel(f.source)));
            tr.appendChild(el('td', null, statusLabel(f.status)));
            tr.appendChild(el('td', null, f.totalPrice != null ? (f.totalPrice + ' 元') : '-'));
            tr.appendChild(el('td', 'small text-muted', fmt(f.favoritedAt)));
            var ops = el('td', 'text-end');
            var wrap = el('div', 'd-inline-flex gap-1 flex-wrap justify-content-end');
            if (f.accessible) {
                if (f.status === 1) {
                    wrap.appendChild(btn('查看', 'btn-outline-primary', function () { window.location.href = '/share/' + encodeURIComponent(f.shareCode); }));
                } else {
                    wrap.appendChild(btn('查看', 'btn-outline-primary', function () { window.location.href = '/my/builds/' + encodeURIComponent(f.buildId); }));
                }
            }
            wrap.appendChild(btn('取消收藏', 'btn-outline-secondary', function () { unfavorite(f); }));
            ops.appendChild(wrap);
            tr.appendChild(ops);
            body.appendChild(tr);
        });
    }

    function reload() {
        return request('/api/favorite/list').then(function (data) {
            items = data || [];
            render();
        }).catch(handleError);
    }

    function unfavorite(f) {
        request('/api/build/' + encodeURIComponent(f.buildId) + '/favorite', { method: 'DELETE' })
            .then(function () { showAlert('已取消收藏', 'success'); return reload(); })
            .catch(handleError);
    }

    reload();
})();
