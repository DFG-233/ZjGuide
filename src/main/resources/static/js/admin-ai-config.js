/**
 * 后台 AI 配置管理页面交互（A06）。
 * 与后端契约见 AiConfigApi 与 AiConfigView / AiConfigSaveRequest。
 */
(function () {
    'use strict';

    var configs = [];
    var editing = false;
    var modal = null;

    var pageAlert = document.getElementById('pageAlert');
    var secretWarning = document.getElementById('secretWarning');
    var table = document.getElementById('configTable');
    var body = document.getElementById('configBody');
    var emptyState = document.getElementById('emptyState');
    var form = document.getElementById('configForm');
    var configId = document.getElementById('configId');
    var providerName = document.getElementById('providerName');
    var baseUrl = document.getElementById('baseUrl');
    var model = document.getElementById('model');
    var apiKey = document.getElementById('apiKey');
    var keyHint = document.getElementById('keyHint');
    var clearKey = document.getElementById('clearKey');
    var clearKeyWrap = document.getElementById('clearKeyWrap');
    var temperature = document.getElementById('temperature');
    var timeoutSeconds = document.getElementById('timeoutSeconds');
    var modalTitle = document.getElementById('modalTitle');
    var saveBtn = document.getElementById('saveBtn');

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

    function actionButton(label, cls, handler) {
        var btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'btn btn-sm ' + cls;
        btn.textContent = label;
        btn.addEventListener('click', handler);
        return btn;
    }

    function render() {
        body.textContent = '';
        if (!configs || configs.length === 0) {
            table.classList.add('d-none');
            emptyState.classList.remove('d-none');
            return;
        }
        emptyState.classList.add('d-none');
        table.classList.remove('d-none');
        configs.forEach(function (c) {
            var tr = document.createElement('tr');
            tr.appendChild(cell(c.providerName));
            var urlTd = cell(c.baseUrl);
            urlTd.className = 'text-break';
            tr.appendChild(urlTd);
            tr.appendChild(cell(c.model));
            tr.appendChild(cell(c.temperature));
            tr.appendChild(cell(c.timeoutSeconds));
            var keyTd = cell(c.keyUsable ? c.maskedKey : (c.maskedKey || ''));
            if (!c.keyUsable && c.maskedKey) {
                keyTd.title = '密钥不可解密，请重新填写';
            }
            tr.appendChild(keyTd);
            var defTd = document.createElement('td');
            if (c.isDefault === 1 || c.isDefault === true) {
                var badge = document.createElement('span');
                badge.className = 'badge text-bg-primary';
                badge.textContent = '默认';
                defTd.appendChild(badge);
            }
            tr.appendChild(defTd);
            var opTd = document.createElement('td');
            opTd.className = 'text-end';
            var wrap = document.createElement('div');
            wrap.className = 'd-inline-flex gap-1 flex-wrap justify-content-end';
            if (!(c.isDefault === 1 || c.isDefault === true)) {
                wrap.appendChild(actionButton('设为默认', 'btn-outline-primary', function () { setDefault(c); }));
            }
            wrap.appendChild(actionButton('测试连接', 'btn-outline-secondary', function (e) { testConfig(c, e.target); }));
            wrap.appendChild(actionButton('编辑', 'btn-outline-secondary', function () { openEdit(c); }));
            wrap.appendChild(actionButton('删除', 'btn-outline-danger', function () { removeConfig(c); }));
            opTd.appendChild(wrap);
            tr.appendChild(opTd);
            body.appendChild(tr);
        });
    }

    function load() {
        showAlert('');
        return request('/admin/api/ai-configs').then(function (data) {
            configs = data || [];
            render();
        }).catch(handleError);
    }

    /** D2：读取加密主密钥是否已配置，未配置时在页面顶部常驻告警。 */
    function loadStatus() {
        return request('/admin/api/ai-configs/status').then(function (data) {
            if (data && data.keySecretConfigured) {
                secretWarning.classList.add('d-none');
            } else {
                secretWarning.classList.remove('d-none');
            }
        }).catch(function () {
            // 状态查询失败不阻断主流程，静默处理
            secretWarning.classList.add('d-none');
        });
    }

    function resetForm() {
        form.reset();
        configId.value = '';
        temperature.value = '0.30';
        timeoutSeconds.value = '20';
        clearKey.checked = false;
        clearKey.disabled = false;
        keyHint.textContent = '新增配置时必须填写 API Key。';
        apiKey.placeholder = '';
        editing = false;
    }

    function openCreate() {
        resetForm();
        modalTitle.textContent = '新增配置';
        modal.show();
    }

    function openEdit(c) {
        resetForm();
        editing = true;
        modalTitle.textContent = '编辑配置';
        configId.value = c.id;
        providerName.value = c.providerName || '';
        baseUrl.value = c.baseUrl || '';
        model.value = c.model || '';
        temperature.value = c.temperature != null ? c.temperature : '0.30';
        timeoutSeconds.value = c.timeoutSeconds != null ? c.timeoutSeconds : '20';
        keyHint.textContent = c.keyUsable ? ('当前密钥：' + c.maskedKey + '；留空表示不修改。') : '当前密钥不可用，请重新填写或清空。';
        apiKey.placeholder = '留空表示不修改';
        modal.show();
    }

    function save() {
        var payload = {
            providerName: providerName.value.trim(),
            baseUrl: baseUrl.value.trim(),
            model: model.value.trim(),
            temperature: temperature.value === '' ? null : Number(temperature.value),
            timeoutSeconds: timeoutSeconds.value === '' ? null : parseInt(timeoutSeconds.value, 10),
            clearKey: clearKey.checked
        };
        if (apiKey.value.trim()) {
            payload.apiKey = apiKey.value.trim();
        }
        var id = configId.value;
        var url = id ? '/admin/api/ai-configs/' + encodeURIComponent(id) : '/admin/api/ai-configs';
        var method = id ? 'PUT' : 'POST';
        saveBtn.disabled = true;
        request(url, { method: method, body: JSON.stringify(payload) })
            .then(function (saved) {
                modal.hide();
                // D3：新增后未成为默认配置时，明确告知还需「设为默认」才生效
                if (!id && saved && saved.isDefault !== 1) {
                    showAlert('已保存，但当前已有默认配置；如需让这条生效，请点击「设为默认」。', 'warning');
                } else if (!id && saved && saved.isDefault === 1) {
                    showAlert('保存成功，已自动设为默认配置，AI 将使用该供应商。', 'success');
                } else {
                    showAlert('保存成功', 'success');
                }
                return load();
            })
            .catch(function (err) { modal.hide(); handleError(err); })
            .finally(function () { saveBtn.disabled = false; });
    }

    function setDefault(c) {
        request('/admin/api/ai-configs/' + encodeURIComponent(c.id) + '/default', { method: 'PUT' })
            .then(function () { showAlert('已设为默认配置', 'success'); return load(); })
            .catch(handleError);
    }

    function testConfig(c, btn) {
        var old = btn.textContent;
        btn.disabled = true;
        btn.textContent = '测试中…';
        request('/admin/api/ai-configs/' + encodeURIComponent(c.id) + '/test', { method: 'POST' })
            .then(function (r) {
                if (r.success) {
                    showAlert('连接成功，耗时 ' + r.latencyMs + ' ms', 'success');
                } else {
                    showAlert('连接失败：' + (r.message || '未知原因'), 'warning');
                }
            })
            .catch(handleError)
            .finally(function () { btn.disabled = false; btn.textContent = old; });
    }

    function removeConfig(c) {
        if (!window.confirm('确定删除该配置？')) { return; }
        request('/admin/api/ai-configs/' + encodeURIComponent(c.id), { method: 'DELETE' })
            .then(function () { showAlert('已删除配置', 'success'); return load(); })
            .catch(handleError);
    }

    document.getElementById('addBtn').addEventListener('click', openCreate);
    form.addEventListener('submit', function (e) { e.preventDefault(); save(); });
    apiKey.addEventListener('input', function () {
        if (apiKey.value.trim()) { clearKey.checked = false; }
    });
    clearKey.addEventListener('change', function () {
        apiKey.disabled = clearKey.checked;
        if (clearKey.checked) { apiKey.value = ''; }
    });

    document.addEventListener('DOMContentLoaded', function () {
        modal = new bootstrap.Modal(document.getElementById('configModal'));
        loadStatus();
        load();
    });
})();
