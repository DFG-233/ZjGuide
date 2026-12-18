/**
 * 我的配置列表页交互（U04）。复用 B03 /api/build 与 B04 /share。
 */
(function () {
    'use strict';

    var builds = [];
    var favoriteStates = {};
    var shareModal = null;
    var currentShare = null;

    var pageAlert = document.getElementById('pageAlert');
    var table = document.getElementById('buildTable');
    var body = document.getElementById('buildBody');
    var emptyState = document.getElementById('emptyState');
    var shareTitle = document.getElementById('shareTitle');
    var shareDraftHint = document.getElementById('shareDraftHint');
    var shareReady = document.getElementById('shareReady');
    var shareLink = document.getElementById('shareLink');
    var publishFromShareBtn = document.getElementById('publishFromShareBtn');
    var copyShareBtn = document.getElementById('copyShareBtn');

    function showAlert(message, type) {
        if (!message) {
            pageAlert.classList.add('d-none');
            return;
        }
        pageAlert.className = 'alert alert-' + (type || 'info');
        pageAlert.textContent = message;
        pageAlert.classList.remove('d-none');
    }

    function handleError(err) {
        if (err && err.code === 401) {
            window.location.href = '/login?returnUrl=' + encodeURIComponent(window.location.pathname);
            return;
        }
        if (err && err.code === 403) {
            showAlert('无权操作该方案', 'danger');
            return;
        }
        if (err && err.code === 404) {
            showAlert('方案不存在或已被删除', 'warning');
            reload();
            return;
        }
        if (err && err.code >= 400 && err.code < 500) {
            showAlert('请求有误：' + (err.message || '请检查操作'), 'danger');
            return;
        }
        if (err && err.code >= 500) {
            showAlert('服务暂时不可用，请稍后重试', 'danger');
            return;
        }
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

    function render() {
        body.textContent = '';
        if (!builds || builds.length === 0) {
            table.classList.add('d-none');
            emptyState.classList.remove('d-none');
            return;
        }
        emptyState.classList.add('d-none');
        table.classList.remove('d-none');
        builds.forEach(function (b) {
            var tr = document.createElement('tr');
            tr.appendChild(el('td', null, b.title));
            tr.appendChild(el('td', null, sourceLabel(b.source)));
            var st = el('td');
            var badge = el('span', b.status === 1 ? 'badge text-bg-success' : 'badge text-bg-secondary', statusLabel(b.status));
            st.appendChild(badge);
            tr.appendChild(st);
            tr.appendChild(el('td', null, b.totalPrice != null ? (b.totalPrice + ' 元') : '-'));
            tr.appendChild(el('td', 'small text-muted', b.updatedAt ? String(b.updatedAt).replace('T', ' ') : ''));
            var ops = el('td', 'text-end');
            var wrap = el('div', 'd-inline-flex gap-1 flex-wrap justify-content-end');
            wrap.appendChild(btn('查看/编辑', 'btn-outline-primary', function () { window.location.href = '/my/builds/' + encodeURIComponent(b.id); }));
            var favBtn = btn(favoriteStates[b.id] ? '已收藏' : '收藏', favoriteStates[b.id] ? 'btn-outline-success' : 'btn-outline-primary', function () { toggleFavorite(b, favBtn); });
            wrap.appendChild(favBtn);
            if (b.status === 1) {
                wrap.appendChild(btn('分享', 'btn-outline-secondary', function () { openShare(b); }));
            } else {
                wrap.appendChild(btn('设为公开', 'btn-outline-success', function () { setStatus(b, 1, '已设为公开，可点击分享'); }));
            }
            if (b.status === 1) {
                wrap.appendChild(btn('转草稿', 'btn-outline-warning', function () { setStatus(b, 0, '已转为草稿，分享链接将不可访问'); }));
            }
            wrap.appendChild(btn('删除', 'btn-outline-danger', function () { removeBuild(b); }));
            ops.appendChild(wrap);
            tr.appendChild(ops);
            body.appendChild(tr);
        });
    }

    function reload() {
        return request('/api/build').then(function (data) {
            builds = data || [];
            return Promise.all(builds.map(function (b) {
                return request('/api/build/' + encodeURIComponent(b.id) + '/favorite').then(function (s) {
                    favoriteStates[b.id] = !!(s && s.favorited);
                }).catch(function () { favoriteStates[b.id] = false; });
            })).then(function () { render(); });
        }).catch(handleError);
    }

    function toggleFavorite(b, btnEl) {
        var currently = !!favoriteStates[b.id];
        var method = currently ? 'DELETE' : 'POST';
        btnEl.disabled = true;
        request('/api/build/' + encodeURIComponent(b.id) + '/favorite', { method: method })
            .then(function (state) {
                favoriteStates[b.id] = !!(state && state.favorited);
                showAlert(currently ? '已取消收藏' : '已收藏该方案', 'success');
                render();
            })
            .catch(function (err) { btnEl.disabled = false; handleError(err); });
    }

    /** 切换公开/草稿：先取详情，再整体提交完整明细（B03 要求明细 1~9 条）。 */
    function setStatus(b, status, successMsg) {
        request('/api/build/' + encodeURIComponent(b.id)).then(function (detail) {
            return request('/api/build/' + encodeURIComponent(b.id), {
                method: 'PUT',
                body: JSON.stringify({
                    title: b.title,
                    source: b.source,
                    status: status,
                    items: (detail.items || []).map(function (it) {
                        return { hardwareId: it.hardwareId, category: it.category, qty: it.qty };
                    })
                })
            });
        }).then(function () {
            showAlert(successMsg, 'success');
            return reload();
        }).catch(handleError);
    }

    function openShare(b) {
        currentShare = b;
        shareTitle.textContent = '分享：' + b.title;
        shareDraftHint.classList.add('d-none');
        shareReady.classList.remove('d-none');
        publishFromShareBtn.classList.add('d-none');
        copyShareBtn.classList.remove('d-none');
        shareLink.value = window.location.origin + '/share/' + b.shareCode;
        shareModal.show();
    }

    function removeBuild(b) {
        if (!window.confirm('确定删除「' + b.title + '」？删除后不可恢复。')) { return; }
        request('/api/build/' + encodeURIComponent(b.id), { method: 'DELETE' })
            .then(function () { showAlert('已删除方案', 'success'); return reload(); })
            .catch(handleError);
    }

    document.addEventListener('DOMContentLoaded', function () {
        shareModal = new bootstrap.Modal(document.getElementById('shareModal'));
        copyShareBtn.addEventListener('click', function () {
            if (navigator.clipboard) {
                navigator.clipboard.writeText(shareLink.value).then(function () { showAlert('已复制分享链接', 'success'); });
            } else {
                shareLink.select();
                document.execCommand('copy');
                showAlert('已复制分享链接', 'success');
            }
        });
        publishFromShareBtn.addEventListener('click', function () {
            if (currentShare) { setStatus(currentShare, 1, '已设为公开，可分享'); shareModal.hide(); }
        });
        reload();
    });
})();
