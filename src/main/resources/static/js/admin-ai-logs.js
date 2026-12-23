/**
 * 后台 AI 调用日志页面交互（D4）。
 * 复用既有接口 GET /admin/api/ai-logs 与 /admin/api/ai-logs/stats，不新增后端逻辑。
 */
(function () {
    'use strict';

    var PAGE_SIZE = 20;

    var pageAlert = document.getElementById('pageAlert');
    var statsRow = document.getElementById('statsRow');
    var table = document.getElementById('logTable');
    var body = document.getElementById('logBody');
    var emptyState = document.getElementById('emptyState');
    var pageInfo = document.getElementById('pageInfo');
    var prevBtn = document.getElementById('prevBtn');
    var nextBtn = document.getElementById('nextBtn');
    var filterForm = document.getElementById('filterForm');
    var statusFilter = document.getElementById('statusFilter');
    var modelFilter = document.getElementById('modelFilter');
    var fromFilter = document.getElementById('fromFilter');
    var toFilter = document.getElementById('toFilter');
    var refreshBtn = document.getElementById('refreshBtn');

    var currentPage = 1;
    var totalPages = 1;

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
        if (err && err.code >= 500) {
            showAlert('服务暂时不可用，请稍后重试', 'danger');
            return;
        }
        showAlert((err && err.message) || '请求失败，请稍后重试', 'danger');
    }

    function request(url) {
        return fetch(url, { credentials: 'same-origin' }).then(function (resp) {
            return resp.json().catch(function () { return null; }).then(function (json) {
                if (resp.status === 401) { throw { code: 401 }; }
                if (resp.status === 403) { throw { code: 403, message: (json && json.message) || '没有访问权限' }; }
                if (!resp.ok) {
                    throw { code: json ? json.code : resp.status, message: (json && json.message) || ('HTTP ' + resp.status) };
                }
                if (!json || json.code !== 0) {
                    throw { code: json ? json.code : 0, message: (json && json.message) || '请求失败' };
                }
                return json.data;
            });
        });
    }

    function cell(text, cls) {
        var td = document.createElement('td');
        td.textContent = text == null ? '' : String(text);
        if (cls) { td.className = cls; }
        return td;
    }

    function statusBadge(status) {
        var td = document.createElement('td');
        var badge = document.createElement('span');
        var map = {
            SUCCESS: 'text-bg-success',
            FALLBACK: 'text-bg-warning',
            FAILED: 'text-bg-danger'
        };
        badge.className = 'badge ' + (map[status] || 'text-bg-secondary');
        badge.textContent = status || '未知';
        td.appendChild(badge);
        return td;
    }

    function statCard(label, value) {
        var col = document.createElement('div');
        col.className = 'col-sm-6 col-lg-3';
        var card = document.createElement('div');
        card.className = 'card h-100';
        var bodyDiv = document.createElement('div');
        bodyDiv.className = 'card-body';
        var title = document.createElement('div');
        title.className = 'text-muted small';
        title.textContent = label;
        var val = document.createElement('div');
        val.className = 'h5 mb-0';
        val.textContent = value == null ? '—' : String(value);
        bodyDiv.appendChild(title);
        bodyDiv.appendChild(val);
        card.appendChild(bodyDiv);
        col.appendChild(card);
        return col;
    }

    function percent(value) {
        if (value == null) { return null; }
        return (Math.round(value * 10000) / 100) + '%';
    }

    function renderStats(stats) {
        statsRow.textContent = '';
        if (!stats) { return; }
        statsRow.appendChild(statCard('调用总量', stats.total));
        statsRow.appendChild(statCard('成功率', percent(stats.successRate)));
        statsRow.appendChild(statCard('平均延迟', stats.avgLatencyMs == null ? null : (Math.round(stats.avgLatencyMs) + ' ms')));
        statsRow.appendChild(statCard('累计 tokens', stats.totalTokens));
        statsRow.appendChild(statCard('成功', stats.successCount));
        statsRow.appendChild(statCard('降级', stats.fallbackCount));
        statsRow.appendChild(statCard('失败', stats.failedCount));
        statsRow.appendChild(statCard('模型调用次数', stats.modelCallCount));
    }

    function buildQuery(page) {
        var params = new URLSearchParams();
        params.set('page', String(page));
        params.set('size', String(PAGE_SIZE));
        if (statusFilter.value) { params.set('status', statusFilter.value); }
        if (modelFilter.value.trim()) { params.set('model', modelFilter.value.trim()); }
        if (fromFilter.value.trim()) { params.set('from', fromFilter.value.trim()); }
        if (toFilter.value.trim()) { params.set('to', toFilter.value.trim()); }
        return params.toString();
    }

    function render(records) {
        body.textContent = '';
        if (!records || records.length === 0) {
            table.classList.add('d-none');
            emptyState.classList.remove('d-none');
            return;
        }
        emptyState.classList.add('d-none');
        table.classList.remove('d-none');
        records.forEach(function (r) {
            var tr = document.createElement('tr');
            tr.appendChild(cell(r.createdAt));
            tr.appendChild(statusBadge(r.status));
            tr.appendChild(cell(r.model));
            tr.appendChild(cell(r.tokens, 'text-end'));
            tr.appendChild(cell(r.latencyMs, 'text-end'));
            tr.appendChild(cell(r.userId));
            var errTd = cell(r.errorMessage, 'text-break small');
            if (r.errorMessage) { errTd.title = r.errorMessage; }
            tr.appendChild(errTd);
            body.appendChild(tr);
        });
    }

    function loadStats() {
        var params = new URLSearchParams();
        if (fromFilter.value.trim()) { params.set('from', fromFilter.value.trim()); }
        if (toFilter.value.trim()) { params.set('to', toFilter.value.trim()); }
        var qs = params.toString();
        return request('/admin/api/ai-logs/stats' + (qs ? '?' + qs : ''))
            .then(renderStats)
            .catch(function () { /* 统计失败不影响列表 */ });
    }

    function loadPage(page) {
        showAlert('');
        return request('/admin/api/ai-logs?' + buildQuery(page))
            .then(function (data) {
                var records = (data && data.records) || [];
                currentPage = data && data.page ? data.page : page;
                var total = data && data.total ? data.total : 0;
                totalPages = Math.max(1, Math.ceil(total / PAGE_SIZE));
                render(records);
                pageInfo.textContent = '共 ' + total + ' 条，第 ' + currentPage + ' / ' + totalPages + ' 页';
                prevBtn.disabled = currentPage <= 1;
                nextBtn.disabled = currentPage >= totalPages;
            })
            .catch(handleError);
    }

    function reload() {
        loadStats();
        return loadPage(1);
    }

    filterForm.addEventListener('submit', function (e) {
        e.preventDefault();
        reload();
    });
    refreshBtn.addEventListener('click', reload);
    prevBtn.addEventListener('click', function () {
        if (currentPage > 1) { loadPage(currentPage - 1); }
    });
    nextBtn.addEventListener('click', function () {
        if (currentPage < totalPages) { loadPage(currentPage + 1); }
    });

    document.addEventListener('DOMContentLoaded', reload);
})();
