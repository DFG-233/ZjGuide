/**
 * 我的配置详情/编辑页交互（U04）。复用 B03 /api/build/{id}。
 */
(function () {
    'use strict';

    var SLOT_LABELS = {
        CPU: 'CPU', MOTHERBOARD: '主板', RAM: '内存', GPU: '显卡', SSD: '硬盘',
        PSU: '电源', CASE: '机箱', COOLER: '散热器', MONITOR: '显示器'
    };

    var buildId = document.getElementById('buildId').getAttribute('data-id');
    var pageAlert = document.getElementById('pageAlert');
    var titleInput = document.getElementById('titleInput');
    var statusSelect = document.getElementById('statusSelect');
    var totalPrice = document.getElementById('totalPrice');
    var itemBody = document.getElementById('itemBody');
    var saveBtn = document.getElementById('saveBuildBtn');
    var deleteBtn = document.getElementById('deleteBuildBtn');
    var favoriteBtn = document.getElementById('favoriteBtn');

    var build = null;
    var favorited = false;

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
            return;
        }
        if (err && err.code >= 400 && err.code < 500) {
            showAlert('请求有误：' + (err.message || '请检查输入'), 'danger');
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

    function render() {
        if (!build) { return; }
        titleInput.value = build.title || '';
        statusSelect.value = String(build.status);
        totalPrice.textContent = build.totalPrice != null ? (build.totalPrice + ' 元') : '-';
        itemBody.textContent = '';
        (build.items || []).forEach(function (it, index) {
            var tr = el('tr');
            tr.appendChild(el('td', null, SLOT_LABELS[it.category] || it.category));
            tr.appendChild(el('td', null, (it.brand || '') + ' ' + (it.model || '')));
            var qtyTd = el('td');
            var qtyInput = document.createElement('input');
            qtyInput.type = 'number';
            qtyInput.min = '1';
            qtyInput.step = '1';
            qtyInput.className = 'form-control form-control-sm';
            qtyInput.value = it.qty;
            qtyInput.addEventListener('change', function () {
                var v = parseInt(qtyInput.value, 10);
                if (!v || v < 1) { qtyInput.value = it.qty; return; }
                it.qty = v;
            });
            qtyTd.appendChild(qtyInput);
            tr.appendChild(qtyTd);
            tr.appendChild(el('td', null, it.unitPrice != null ? (it.unitPrice + ' 元') : '-'));
            tr.appendChild(el('td', null, it.platform || '-'));
            var opTd = el('td', 'text-end');
            var remove = el('button', 'btn btn-sm btn-outline-danger', '移除');
            remove.type = 'button';
            remove.addEventListener('click', function () {
                if ((build.items || []).length <= 1) {
                    showAlert('至少保留一件配件', 'warning');
                    return;
                }
                build.items.splice(index, 1);
                render();
            });
            opTd.appendChild(remove);
            tr.appendChild(opTd);
            itemBody.appendChild(tr);
        });
    }

    function updateFavoriteBtn() {
        if (!favoriteBtn) { return; }
        favoriteBtn.classList.remove('d-none');
        favoriteBtn.textContent = favorited ? '已收藏' : '收藏';
        favoriteBtn.className = 'btn ' + (favorited ? 'btn-outline-success' : 'btn-outline-primary');
    }

    function toggleFavorite() {
        if (!favoriteBtn) { return; }
        request('/api/build/' + encodeURIComponent(buildId) + '/favorite', { method: favorited ? 'DELETE' : 'POST' })
            .then(function (state) {
                favorited = !!(state && state.favorited);
                updateFavoriteBtn();
                showAlert(favorited ? '已收藏该方案' : '已取消收藏', 'success');
            })
            .catch(handleError);
    }

    function load() {
        return request('/api/build/' + encodeURIComponent(buildId)).then(function (data) {
            build = data;
            render();
            return request('/api/build/' + encodeURIComponent(buildId) + '/favorite').then(function (s) {
                favorited = !!(s && s.favorited);
                updateFavoriteBtn();
            });
        }).catch(handleError);
    }

    function save() {
        if (!build) { return; }
        var title = titleInput.value.trim();
        if (!title) {
            showAlert('标题不能为空', 'warning');
            return;
        }
        if (!build.items || build.items.length === 0) {
            showAlert('至少保留一件配件', 'warning');
            return;
        }
        saveBtn.disabled = true;
        request('/api/build/' + encodeURIComponent(buildId), {
            method: 'PUT',
            body: JSON.stringify({
                title: title,
                source: build.source,
                status: parseInt(statusSelect.value, 10),
                items: build.items.map(function (it) {
                    return { hardwareId: it.hardwareId, category: it.category, qty: it.qty };
                })
            })
        }).then(function (data) {
            build = data;
            render();
            showAlert('保存成功', 'success');
        }).catch(handleError).finally(function () {
            saveBtn.disabled = false;
        });
    }

    saveBtn.addEventListener('click', save);
    if (favoriteBtn) { favoriteBtn.addEventListener('click', toggleFavorite); }
    deleteBtn.addEventListener('click', function () {
        if (!build) { return; }
        if (!window.confirm('确定删除「' + build.title + '」？删除后不可恢复。')) { return; }
        request('/api/build/' + encodeURIComponent(buildId), { method: 'DELETE' })
            .then(function () { window.location.href = '/my/builds'; })
            .catch(handleError);
    });

    load();
})();
