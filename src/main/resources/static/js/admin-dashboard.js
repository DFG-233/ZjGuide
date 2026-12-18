/**
 * 后台仪表盘页面交互（X01）。消费 /admin/api/dashboard/stats。
 */
(function () {
    'use strict';

    var pageAlert = document.getElementById('pageAlert');
    var metricRow = document.getElementById('metricRow');
    var categoryBody = document.getElementById('categoryBody');
    var topBody = document.getElementById('topBody');
    var topTable = document.getElementById('topTable');
    var topEmpty = document.getElementById('topEmpty');
    var refreshBtn = document.getElementById('refreshBtn');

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
        if (err && err.code === 403) { showAlert('没有访问权限', 'danger'); return; }
        if (err && err.code >= 500) { showAlert('服务暂时不可用，请稍后重试', 'danger'); return; }
        if (err && err.code >= 400) { showAlert('请求有误：' + (err.message || ''), 'danger'); return; }
        showAlert('网络连接失败，请检查网络后重试', 'danger');
    }

    function request(url) {
        return fetch(url, { credentials: 'same-origin' }).then(function (resp) {
            return resp.json().catch(function () { return null; }).then(function (json) {
                if (resp.status === 401) { throw { code: 401 }; }
                if (resp.status === 403) { throw { code: 403, message: (json && json.message) || '没有权限' }; }
                if (!resp.ok) { throw { code: json ? json.code : resp.status, message: (json && json.message) || ('HTTP ' + resp.status) }; }
                if (!json || json.code !== 0) { throw { code: json ? json.code : 0, message: (json && json.message) || '加载失败' }; }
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

    function pct(v) {
        if (v == null) { return '-'; }
        return (v * 100).toFixed(1) + '%';
    }

    function metric(label, value, hint) {
        var col = el('div', 'col-6 col-md-4 col-xl-3');
        var card = el('div', 'card h-100');
        var body = el('div', 'card-body');
        body.appendChild(el('div', 'text-muted small', label));
        body.appendChild(el('div', 'h4 mb-1', value));
        if (hint) { body.appendChild(el('div', 'text-muted small', hint)); }
        card.appendChild(body);
        col.appendChild(card);
        metricRow.appendChild(col);
    }

    function render(data) {
        metricRow.textContent = '';
        var hw = data.hardware || {};
        var b = data.builds || {};
        var ai = data.ai || {};

        metric('在售硬件', hw.totalOnSale != null ? hw.totalOnSale : 0, '9 类目在售型号');
        metric('方案数', b.total != null ? b.total : 0,
            '手工 ' + (b.manualCount || 0) + ' · AI ' + (b.aiCount || 0) + ' · 预置 ' + (b.presetCount || 0));
        metric('公开方案', b.publicCount != null ? b.publicCount : 0, 'status=1');
        metric('AI 调用量', ai.total != null ? ai.total : 0,
            '模型调用 ' + (ai.modelCallCount || 0) + ' 次');
        metric('成功率', pct(ai.successRate),
            '成功 ' + (ai.successCount || 0) + ' / 降级 ' + (ai.fallbackCount || 0) + ' / 失败 ' + (ai.failedCount || 0));
        metric('平均延迟', ai.avgLatencyMs != null ? (ai.avgLatencyMs + ' ms') : '-', '模型调用耗时均值');
        metric('token 估算成本', data.tokenCostYuan != null ? ('¥ ' + data.tokenCostYuan) : '-',
            '合计 ' + (ai.totalTokens || 0) + ' tokens');
        metric('价格覆盖率', pct(data.priceCoverage), '有有效报价的在售硬件占比');

        categoryBody.textContent = '';
        (hw.categories || []).forEach(function (c) {
            var tr = el('tr');
            tr.appendChild(el('td', null, c.label || c.category));
            tr.appendChild(el('td', 'text-end', c.count));
            categoryBody.appendChild(tr);
        });

        topBody.textContent = '';
        var parts = data.topParts || [];
        if (parts.length === 0) {
            topTable.classList.add('d-none');
            topEmpty.classList.remove('d-none');
            return;
        }
        topEmpty.classList.add('d-none');
        topTable.classList.remove('d-none');
        parts.forEach(function (p) {
            var tr = el('tr');
            tr.appendChild(el('td', null, p.rank));
            tr.appendChild(el('td', null, p.label || p.category));
            tr.appendChild(el('td', null, (p.brand || '') + ' ' + (p.model || '')));
            tr.appendChild(el('td', 'text-end', p.usedCount));
            topBody.appendChild(tr);
        });
    }

    function load() {
        showAlert('');
        refreshBtn.disabled = true;
        return request('/admin/api/dashboard/stats')
            .then(render)
            .catch(handleError)
            .finally(function () { refreshBtn.disabled = false; });
    }

    refreshBtn.addEventListener('click', load);
    load();
})();
