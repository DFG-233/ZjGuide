/**
 * 分享页收藏按钮（U05）：已登录用户可收藏/取消收藏，游客点击跳登录回跳。
 */
(function () {
    'use strict';
    var btn = document.getElementById('shareFavBtn');
    var idEl = document.getElementById('shareBuildId');
    var loginEl = document.getElementById('shareLoggedIn');
    if (!btn || !idEl) { return; }
    var buildId = idEl.getAttribute('data-id');
    var loggedIn = loginEl && loginEl.getAttribute('data-logged-in') === 'true';
    var favorited = false;
    btn.classList.remove('d-none');

    function render() {
        btn.textContent = loggedIn ? (favorited ? '已收藏' : '收藏') : '登录后收藏';
        btn.className = 'btn btn-sm ' + (loggedIn && favorited ? 'btn-outline-success' : 'btn-outline-primary');
    }

    function handleError(err) {
        if (err && err.code === 401) {
            window.location.href = '/login?returnUrl=' + encodeURIComponent(window.location.pathname);
            return;
        }
        window.alert('操作失败：' + ((err && err.message) || '请稍后重试'));
    }

    function request(url, options) {
        var opts = options || {};
        opts.credentials = 'same-origin';
        return fetch(url, opts).then(function (resp) {
            return resp.json().catch(function () { return null; }).then(function (json) {
                if (resp.status === 401) { throw { code: 401 }; }
                if (!resp.ok) { throw { code: json ? json.code : resp.status, message: (json && json.message) || ('HTTP ' + resp.status) }; }
                if (!json || json.code !== 0) { throw { code: json ? json.code : 0, message: (json && json.message) || '操作失败' }; }
                return json.data;
            });
        });
    }

    function loadState() {
        request('/api/build/' + encodeURIComponent(buildId) + '/favorite').then(function (s) {
            favorited = !!(s && s.favorited);
            render();
        }).catch(function (err) {
            if (err && err.code === 401) { loggedIn = false; render(); } else { handleError(err); }
        });
    }

    btn.addEventListener('click', function () {
        if (!loggedIn) {
            window.location.href = '/login?returnUrl=' + encodeURIComponent(window.location.pathname);
            return;
        }
        btn.disabled = true;
        request('/api/build/' + encodeURIComponent(buildId) + '/favorite', { method: favorited ? 'DELETE' : 'POST' })
            .then(function (s) { favorited = !!(s && s.favorited); render(); })
            .catch(handleError)
            .finally(function () { btn.disabled = false; });
    });

    render();
    if (loggedIn) { loadState(); }
})();
