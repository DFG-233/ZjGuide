/**
 * 后台提示词管理页面交互（A07）。
 */
(function () {
    'use strict';

    var prompts = [];
    var currentDetail = null;
    var detailModal = null;
    var editModal = null;

    var pageAlert = document.getElementById('pageAlert');
    var codeFilter = document.getElementById('codeFilter');
    var table = document.getElementById('promptTable');
    var body = document.getElementById('promptBody');
    var emptyState = document.getElementById('emptyState');
    var form = document.getElementById('promptForm');
    var formCode = document.getElementById('formCode');
    var formContent = document.getElementById('formContent');
    var contentCount = document.getElementById('contentCount');
    var saveBtn = document.getElementById('saveBtn');
    var detailTitle = document.getElementById('detailTitle');
    var detailContent = document.getElementById('detailContent');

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
            showAlert('没有访问权限', 'danger');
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
        if (opts.body) {
            opts.headers['Content-Type'] = 'application/json';
        }
        return fetch(url, opts).then(function (resp) {
            return resp.json().catch(function () { return null; }).then(function (json) {
                if (resp.status === 401) { throw { code: 401 }; }
                if (resp.status === 403) { throw { code: 403, message: (json && json.message) || '没有访问权限' }; }
                if (!resp.ok) {
                    throw { code: json ? json.code : resp.status, message: (json && json.message) || ('HTTP ' + resp.status) };
                }
                if (!json || json.code !== 0) {
                    throw { code: json ? json.code : 0, message: (json && json.message) || '操作失败' };
                }
                return json.data;
            });
        });
    }

    function cell(text) {
        var td = document.createElement('td');
        td.textContent = text == null ? '' : String(text);
        return td;
    }

    function button(label, cls, handler) {
        var btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'btn btn-sm ' + cls;
        btn.textContent = label;
        btn.addEventListener('click', handler);
        return btn;
    }

    function formatTime(value) {
        if (!value) { return ''; }
        return String(value).replace('T', ' ');
    }

    function render() {
        body.textContent = '';
        if (!prompts || prompts.length === 0) {
            table.classList.add('d-none');
            emptyState.classList.remove('d-none');
            return;
        }
        emptyState.classList.add('d-none');
        table.classList.remove('d-none');
        prompts.forEach(function (p) {
            var tr = document.createElement('tr');
            tr.appendChild(cell(p.code));
            tr.appendChild(cell('v' + p.version));
            var statusTd = document.createElement('td');
            if (p.enabled === 1) {
                var badge = document.createElement('span');
                badge.className = 'badge text-bg-success';
                badge.textContent = '启用中';
                statusTd.appendChild(badge);
            } else {
                statusTd.textContent = '历史版本';
            }
            tr.appendChild(statusTd);
            tr.appendChild(cell(p.contentLength));
            tr.appendChild(cell(formatTime(p.createdAt)));
            var opTd = document.createElement('td');
            opTd.className = 'text-end';
            var wrap = document.createElement('div');
            wrap.className = 'd-inline-flex gap-1 flex-wrap justify-content-end';
            wrap.appendChild(button('查看', 'btn-outline-secondary', function () { openDetail(p); }));
            wrap.appendChild(button('基于此新增', 'btn-outline-primary', function () { openCreateFrom(p); }));
            if (p.enabled !== 1) {
                wrap.appendChild(button('设为启用', 'btn-outline-success', function () { enablePrompt(p); }));
            }
            opTd.appendChild(wrap);
            tr.appendChild(opTd);
            body.appendChild(tr);
        });
    }

    function load() {
        showAlert('');
        var code = codeFilter.value;
        return request('/admin/api/ai-prompts?code=' + encodeURIComponent(code)).then(function (data) {
            prompts = data || [];
            render();
        }).catch(handleError);
    }

    function updateCount() {
        contentCount.textContent = Array.from(formContent.value).length + ' / 8000';
    }

    function openDetail(p) {
        currentDetail = p;
        detailTitle.textContent = p.code + ' v' + p.version + (p.enabled === 1 ? '（启用中）' : '');
        detailContent.textContent = p.content || '';
        detailModal.show();
    }

    function openCreate() {
        formCode.value = codeFilter.value;
        formCode.disabled = false;
        formContent.value = '';
        updateCount();
        editModal.show();
    }

    function openCreateFrom(p) {
        if (detailModal) { detailModal.hide(); }
        formCode.value = p.code;
        formCode.disabled = true;
        formContent.value = p.content || '';
        updateCount();
        editModal.show();
    }

    function save() {
        var payload = { code: formCode.value, content: formContent.value };
        saveBtn.disabled = true;
        request('/admin/api/ai-prompts', { method: 'POST', body: JSON.stringify(payload) })
            .then(function (created) {
                editModal.hide();
                showAlert('已新增 ' + created.code + ' v' + created.version + '（未启用，需要切换时请点击“设为启用”）', 'success');
                return load();
            })
            .catch(function (err) { editModal.hide(); handleError(err); })
            .finally(function () { saveBtn.disabled = false; });
    }

    function enablePrompt(p) {
        var message = p.enabled === 1 ? '该版本已启用' :
            '确认启用 ' + p.code + ' v' + p.version + '？启用后后续请求将立即使用该版本。';
        if (!window.confirm(message)) { return; }
        request('/admin/api/ai-prompts/' + encodeURIComponent(p.id) + '/enable', { method: 'PUT' })
            .then(function (data) {
                showAlert('已启用 ' + data.code + ' v' + data.version + '，后续请求立即生效', 'success');
                return load();
            })
            .catch(handleError);
    }

    document.getElementById('addBtn').addEventListener('click', openCreate);
    codeFilter.addEventListener('change', load);
    form.addEventListener('submit', function (e) { e.preventDefault(); save(); });
    formContent.addEventListener('input', updateCount);
    document.getElementById('copyToNewBtn').addEventListener('click', function () {
        if (currentDetail) { openCreateFrom(currentDetail); }
    });

    document.addEventListener('DOMContentLoaded', function () {
        detailModal = new bootstrap.Modal(document.getElementById('detailModal'));
        editModal = new bootstrap.Modal(document.getElementById('editModal'));
        updateCount();
        load();
    });
})();
