package com.smc.phone.ytmacro

/**
 * سكربت الوضع التلقائي داخل WebView يوتيوب:
 * يبدأ التشغيل، يرفع الجودة لأعلى دقة متاحة عبر API وقائمة يوتيوب (Desktop + Mobile m.youtube.com)،
 * يتأكد من تغيير الدقة الفعلي وظهور الإطار، ثم يُبلّغ التطبيق لالتقاط الشاشة.
 */
object YoutubeAutoQuality {

    val PRESEED_HIGH_QUALITY_SCRIPT: String = """
        (function() {
            try {
                var exp = Date.now() + 86400000;
                var now = Date.now();
                var payload = JSON.stringify({ data: 'hd2160', expiration: exp, creation: now });
                if (window.localStorage) {
                    window.localStorage.setItem('yt-player-quality', payload);
                }
                if (window.sessionStorage) {
                    window.sessionStorage.setItem('yt-player-quality', payload);
                }
            } catch (e) {}
        })();
    """.trimIndent()

    val LIVE_EDGE_SYNC_SCRIPT: String = """
        (function() {
            try {
                var attempts = 0;
                var timer = setInterval(function() {
                    attempts++;
                    if (attempts > 15) {
                        clearInterval(timer);
                        return;
                    }
                    var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                    var video = document.querySelector('video.html5-main-video') || document.querySelector('video');
                    if (!player || !video) return;
                    var isLive = false;
                    if (typeof player.getVideoData === 'function') {
                        var vd = player.getVideoData();
                        if (vd && vd.isLive) isLive = true;
                    }
                    if (!isLive && typeof player.isLive === 'function' && player.isLive()) isLive = true;
                    if (!isLive && window.location && window.location.pathname && window.location.pathname.indexOf('/live') !== -1) isLive = true;
                    if (!isLive) {
                        var lb = document.querySelector('.ytp-live-badge, ytm-badge-supported-renderer[data-style="BADGE_STYLE_TYPE_LIVE_NOW"], [data-is-live="true"], .ytp-time-display.ytp-live');
                        if (lb) {
                            var cs = window.getComputedStyle(lb);
                            if (cs && cs.display !== 'none' && cs.visibility !== 'hidden') isLive = true;
                        }
                    }
                    if (!isLive) return;
                    var liveBadge = document.querySelector('.ytp-live-badge');
                    if (liveBadge && !liveBadge.classList.contains('ytp-live-badge-is-livehead') && !liveBadge.disabled) {
                        liveBadge.click();
                    }
                    if (typeof player.getDuration === 'function' && typeof player.seekTo === 'function') {
                        var dur = player.getDuration();
                        var cur = (typeof player.getCurrentTime === 'function') ? player.getCurrentTime() : 0;
                        if (dur > 0 && (dur - cur) > 8) {
                            player.seekTo(dur, true);
                        }
                        if (dur > 0 && (dur - cur) <= 8) {
                            clearInterval(timer);
                        }
                    }
                }, 500);
            } catch (e) {}
        })();
    """.trimIndent()

    /**
     * يُستعمل عند فتح رابط يوتيوب يدوياً داخل التطبيق لرفع الدقة لأعلى جودة دون التقاط تلقائي.
     */
    fun buildManualQualityScript(): String = """
        (function() {
            try {
                var exp = Date.now() + 86400000;
                var now = Date.now();
                var payload = JSON.stringify({ data: 'hd2160', expiration: exp, creation: now });
                if (window.localStorage) window.localStorage.setItem('yt-player-quality', payload);
                if (window.sessionStorage) window.sessionStorage.setItem('yt-player-quality', payload);
            } catch (e) {}

            if (window.__ytManualQualTimer) {
                clearInterval(window.__ytManualQualTimer);
                window.__ytManualQualTimer = null;
            }

            var QUALITY_RANK = {
                'highres': 9, 'hd2160': 8, 'hd1440': 7, 'hd1080': 6,
                'hd720': 5, 'large': 4, 'medium': 3, 'small': 2, 'tiny': 1
            };
            var applied = false;
            var attempts = 0;

            window.__ytManualQualTimer = setInterval(function() {
                attempts++;
                if (attempts > 25 || applied) {
                    clearInterval(window.__ytManualQualTimer);
                    window.__ytManualQualTimer = null;
                    return;
                }
                var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                var video = document.querySelector('video.html5-main-video') || document.querySelector('video');
                if (!player || !video) return;

                var levels = [];
                try {
                    if (typeof player.getAvailableQualityData === 'function') {
                        var qd = player.getAvailableQualityData();
                        if (Array.isArray(qd)) {
                            for (var i = 0; i < qd.length; i++) {
                                if (qd[i] && qd[i].quality && qd[i].quality !== 'auto' && qd[i].isPlayable !== false) {
                                    levels.push(qd[i].quality);
                                }
                            }
                        }
                    }
                    if (levels.length === 0 && typeof player.getAvailableQualityLevels === 'function') {
                        var ql = player.getAvailableQualityLevels();
                        if (Array.isArray(ql)) {
                            for (var j = 0; j < ql.length; j++) {
                                if (ql[j] && ql[j] !== 'auto' && ql[j] !== 'unknown') levels.push(ql[j]);
                            }
                        }
                    }
                } catch (e) {}

                if (levels.length > 0) {
                    levels.sort(function(a, b) { return (QUALITY_RANK[b] || 0) - (QUALITY_RANK[a] || 0); });
                    var best = levels[0];
                    try {
                        var pLoad = JSON.stringify({ data: best, expiration: Date.now() + 86400000, creation: Date.now() });
                        if (window.localStorage) window.localStorage.setItem('yt-player-quality', pLoad);
                        if (typeof player.setPlaybackQualityRange === 'function') player.setPlaybackQualityRange(best, best);
                        if (typeof player.setPlaybackQuality === 'function') player.setPlaybackQuality(best);
                        if (!video.paused && video.readyState >= 2 && video.currentTime > 0.2 && typeof player.seekTo === 'function') {
                            player.seekTo(video.currentTime + 0.05, true);
                        }
                        applied = true;
                    } catch (e) {}
                }
            }, 600);
        })();
    """.trimIndent()

    fun buildScript(runId: Int): String = """
        (function() {
            var RUN_ID = $runId;
            if (window.__ytAutoRunId === RUN_ID && window.__ytAutoTimer) {
                return;
            }
            window.__ytAutoRunId = RUN_ID;
            if (window.__ytAutoTimer) {
                clearInterval(window.__ytAutoTimer);
                window.__ytAutoTimer = null;
            }

            try {
                var initPayload = JSON.stringify({ data: 'hd2160', expiration: Date.now() + 86400000, creation: Date.now() });
                if (window.localStorage) window.localStorage.setItem('yt-player-quality', initPayload);
                if (window.sessionStorage) window.sessionStorage.setItem('yt-player-quality', initPayload);
            } catch (e) {}

            var QUALITY_RANK = {
                'highres': 9,
                'hd2160': 8,
                'hd1440': 7,
                'hd1080': 6,
                'hd720': 5,
                'large': 4,
                'medium': 3,
                'small': 2,
                'tiny': 1
            };

            var QUALITY_LABELS = {
                'highres': '4320p Max',
                'hd2160': '2160p 4K',
                'hd1440': '1440p 2K',
                'hd1080': '1080p HD',
                'hd720': '720p HD',
                'large': '480p',
                'medium': '360p',
                'small': '240p',
                'tiny': '144p'
            };

            var QUALITY_MIN_HEIGHT = {
                'highres': 2160,
                'hd2160': 2160,
                'hd1440': 1440,
                'hd1080': 1080,
                'hd720': 720,
                'large': 480,
                'medium': 360,
                'small': 240,
                'tiny': 144
            };

            var startTime = Date.now();
            var requestedQuality = null;
            var qualityAppliedAt = 0;
            var seekNudgeCount = 0;
            var lastSeekNudgeAt = 0;
            var lastLiveSyncAt = 0;
            var liveSyncAttempts = 0;
            var domAttempts = 0;
            var domInProgress = false;
            var lastDomAttemptAt = 0;
            var domPickedRes = 0;
            var confirmCount = 0;
            var firstConfirmPlayTime = -1;
            var firstConfirmDecodedFrames = 0;
            var done = false;

            function isLiveStream(player) {
                try {
                    if (player && typeof player.getVideoData === 'function') {
                        var vd = player.getVideoData();
                        if (vd && vd.isLive) return true;
                    }
                    if (player && typeof player.isLive === 'function' && player.isLive()) return true;
                    if (window.location && window.location.pathname && window.location.pathname.indexOf('/live') !== -1) return true;
                    var liveBadge = document.querySelector(
                        '.ytp-live-badge, .ytp-live, ytm-badge-supported-renderer[data-style="BADGE_STYLE_TYPE_LIVE_NOW"], [data-is-live="true"], .ytp-time-display.ytp-live'
                    );
                    if (liveBadge) {
                        var cs = window.getComputedStyle(liveBadge);
                        if (cs && cs.display !== 'none' && cs.visibility !== 'hidden') return true;
                    }
                } catch (e) {}
                return false;
            }

            function isNearLiveEdge(player, video) {
                try {
                    var liveBadge = document.querySelector('.ytp-live-badge');
                    if (liveBadge && liveBadge.classList.contains('ytp-live-badge-is-livehead')) {
                        return true;
                    }
                    if (player && typeof player.getDuration === 'function' && typeof player.getCurrentTime === 'function') {
                        var dur = player.getDuration();
                        var cur = player.getCurrentTime();
                        if (isFinite(dur) && dur > 20 && (dur - cur) > 15) {
                            return false;
                        }
                    } else if (video && video.seekable && video.seekable.length > 0) {
                        var end = video.seekable.end(video.seekable.length - 1);
                        if (isFinite(end) && end > 20 && (end - video.currentTime) > 15) {
                            return false;
                        }
                    }
                } catch (e) {}
                return true;
            }

            function jumpToLiveEdge(player, video) {
                try {
                    var liveBadge = document.querySelector('.ytp-live-badge');
                    if (liveBadge && !liveBadge.classList.contains('ytp-live-badge-is-livehead') && !liveBadge.disabled) {
                        liveBadge.click();
                    }
                    if (player && typeof player.getDuration === 'function' && typeof player.seekTo === 'function') {
                        var dur = player.getDuration();
                        var cur = (typeof player.getCurrentTime === 'function') ? player.getCurrentTime() : 0;
                        if (isFinite(dur) && dur > 15 && (dur - cur) > 8) {
                            player.seekTo(dur, true);
                        }
                    } else if (video && video.seekable && video.seekable.length > 0) {
                        var end = video.seekable.end(video.seekable.length - 1);
                        if (isFinite(end) && (end - video.currentTime) > 8) {
                            video.currentTime = Math.max(0, end - 0.5);
                        }
                    }
                } catch (e) {}
            }

            function notifyProgress(stage, label) {
                try {
                    if (window.AndroidAutoBridge && window.__ytAutoRunId === RUN_ID) {
                        window.AndroidAutoBridge.onAutoProgress(RUN_ID, stage, String(label || ''));
                    }
                } catch (e) {}
            }

            function finish(ok, label, w, h) {
                if (done || window.__ytAutoRunId !== RUN_ID) return;
                done = true;
                if (window.__ytAutoTimer) {
                    clearInterval(window.__ytAutoTimer);
                    window.__ytAutoTimer = null;
                }
                try {
                    if (window.AndroidAutoBridge) {
                        window.AndroidAutoBridge.onQualityVerified(
                            RUN_ID,
                            !!ok,
                            String(label || ''),
                            Number(w || 0),
                            Number(h || 0)
                        );
                    }
                } catch (e) {}
            }

            function pickHighestQuality(player) {
                var levels = [];
                try {
                    if (typeof player.getAvailableQualityData === 'function') {
                        var qData = player.getAvailableQualityData();
                        if (Array.isArray(qData)) {
                            for (var i = 0; i < qData.length; i++) {
                                var item = qData[i];
                                if (item && item.quality && item.quality !== 'auto' && item.isPlayable !== false) {
                                    levels.push(item.quality);
                                }
                            }
                        }
                    }
                } catch (e) {}

                if (levels.length === 0) {
                    try {
                        if (typeof player.getAvailableQualityLevels === 'function') {
                            var raw = player.getAvailableQualityLevels();
                            if (Array.isArray(raw)) {
                                for (var j = 0; j < raw.length; j++) {
                                    if (raw[j] && raw[j] !== 'auto' && raw[j] !== 'unknown') {
                                        levels.push(raw[j]);
                                    }
                                }
                            }
                        }
                    } catch (e) {}
                }

                if (levels.length === 0) return null;
                levels.sort(function(a, b) {
                    return (QUALITY_RANK[b] || 0) - (QUALITY_RANK[a] || 0);
                });
                return levels[0];
            }

            function isVisibleElement(el) {
                if (!el) return false;
                try {
                    var r = el.getBoundingClientRect();
                    var cs = window.getComputedStyle(el);
                    return r.width > 0 && r.height > 0 && cs.display !== 'none' && cs.visibility !== 'hidden';
                } catch (e) {
                    return true;
                }
            }

            function findMenuItems() {
                var raw = document.querySelectorAll(
                    '.ytp-menuitem, ytm-menu-item, ytm-menu-service-item-renderer, ' +
                    'ytm-bottom-sheet-renderer [role="menuitem"], ytm-bottom-sheet-renderer [role="menuitemradio"], ' +
                    'ytm-bottom-sheet-renderer [role="option"], ytm-bottom-sheet-renderer button, ' +
                    'tp-yt-paper-dialog [role="menuitem"], tp-yt-paper-dialog [role="option"], ' +
                    '[role="menuitem"], [role="menuitemradio"], [role="option"]'
                );
                var visible = [];
                for (var i = 0; i < raw.length; i++) {
                    if (isVisibleElement(raw[i])) visible.push(raw[i]);
                }
                return visible.length > 0 ? visible : Array.prototype.slice.call(raw);
            }

            function pickBestResolutionOption(opts) {
                var bestOpt = null;
                var bestRes = -1;
                for (var k = 0; k < opts.length; k++) {
                    var t = (opts[k].textContent || '').trim();
                    var lower = t.toLowerCase();
                    // تجاهل خيار "Auto (360p)" أو "تلقائي (360p)" حتى لا يلتقط الرقم الموجود داخل التلقائي
                    if (lower.indexOf('auto') !== -1 || lower.indexOf('تلقائي') !== -1 || lower.indexOf('موصى') !== -1 || lower.indexOf('recommended') !== -1) {
                        continue;
                    }
                    var m = t.match(/(\d{3,4})\s*p/i);
                    if (m) {
                        var res = parseInt(m[1], 10);
                        if (res > bestRes) {
                            bestRes = res;
                            bestOpt = opts[k];
                        }
                    }
                }
                return { opt: bestOpt, res: bestRes };
            }

            function closeAnyOpenMenus() {
                try {
                    var menu = document.querySelector('.ytp-settings-menu');
                    if (menu && menu.style && menu.style.display !== 'none') {
                        var btn = document.querySelector('.ytp-settings-button');
                        if (btn) btn.click();
                    }
                    var backdrop = document.querySelector('ytm-bottom-sheet-renderer .bottom-sheet-backdrop, tp-yt-iron-overlay-backdrop');
                    if (backdrop && typeof backdrop.click === 'function') {
                        backdrop.click();
                    }
                } catch (e) {}
            }

            function nudgeBufferFlush(player, video) {
                if (!player || !video) return;
                if (isLiveStream(player)) {
                    jumpToLiveEdge(player, video);
                    return;
                }
                if (seekNudgeCount < 3 && (Date.now() - lastSeekNudgeAt) > 1500 && !video.paused && video.readyState >= 2) {
                    seekNudgeCount++;
                    lastSeekNudgeAt = Date.now();
                    try {
                        var t0 = Math.max(0.1, video.currentTime + 0.08);
                        if (typeof player.seekTo === 'function') {
                            player.seekTo(t0, true);
                        } else {
                            video.currentTime = t0;
                        }
                    } catch (e) {}
                }
            }

            function findSettingsButton() {
                var candidates = [
                    '.ytp-settings-button',
                    'button[aria-label*="Playback settings"]',
                    'button[aria-label*="إعدادات التشغيل"]',
                    'button[aria-label*="Settings"]',
                    'button[aria-label*="الإعدادات"]',
                    'button[aria-label*="إعدادات"]',
                    'ytm-player-settings-button button',
                    'button.player-settings-icon',
                    '.player-controls-top button[aria-haspopup]',
                    '.player-controls-content button[aria-label*="Settings"]',
                    '.player-controls-content button[aria-label*="الإعدادات"]'
                ];
                for (var i = 0; i < candidates.length; i++) {
                    var el = document.querySelector(candidates[i]);
                    if (el && isVisibleElement(el)) return el;
                }
                for (var j = 0; j < candidates.length; j++) {
                    var elAny = document.querySelector(candidates[j]);
                    if (elAny) return elAny;
                }
                return null;
            }

            function tryDomQualityMenu(player, video) {
                if (domInProgress || domAttempts >= 3 || (Date.now() - lastDomAttemptAt) < 4200) return;
                domInProgress = true;
                domAttempts++;
                lastDomAttemptAt = Date.now();

                try {
                    var settingsBtn = findSettingsButton();
                    if (!settingsBtn) {
                        var playerEl = document.getElementById('movie_player') || document.querySelector('ytm-player, .html5-video-player');
                        if (playerEl && typeof playerEl.click === 'function') {
                            playerEl.click();
                        }
                    }

                    setTimeout(function() {
                        if (window.__ytAutoRunId !== RUN_ID || done) {
                            domInProgress = false;
                            return;
                        }
                        var btn = findSettingsButton();
                        if (!btn || typeof btn.click !== 'function') {
                            domInProgress = false;
                            return;
                        }
                        btn.click();

                        setTimeout(function() {
                            if (window.__ytAutoRunId !== RUN_ID || done) {
                                domInProgress = false;
                                return;
                            }
                            var items = findMenuItems();
                            var qualityRow = null;
                            for (var i = 0; i < items.length; i++) {
                                var txt = (items[i].textContent || '').toLowerCase();
                                if (txt.indexOf('quality') !== -1 || txt.indexOf('الجودة') !== -1 || txt.indexOf('جودة') !== -1) {
                                    qualityRow = items[i];
                                    break;
                                }
                            }
                            if (!qualityRow) {
                                closeAnyOpenMenus();
                                domInProgress = false;
                                return;
                            }
                            qualityRow.click();

                            setTimeout(function() {
                                if (window.__ytAutoRunId !== RUN_ID || done) {
                                    domInProgress = false;
                                    return;
                                }
                                var opts = findMenuItems();
                                var directPick = pickBestResolutionOption(opts);
                                if (directPick.opt && typeof directPick.opt.click === 'function') {
                                    domPickedRes = directPick.res;
                                    qualityAppliedAt = Date.now();
                                    directPick.opt.click();
                                    setTimeout(function() {
                                        closeAnyOpenMenus();
                                        nudgeBufferFlush(player, video);
                                        domInProgress = false;
                                    }, 350);
                                    return;
                                }

                                // على يوتيوب موبايل: فتح قائمة "خيارات متقدمة / Advanced" للوصول لأعلى دقة (1080p / 1440p / 2160p)
                                var advOpt = null;
                                var higherPicOpt = null;
                                for (var m = 0; m < opts.length; m++) {
                                    var ot = (opts[m].textContent || '').toLowerCase();
                                    if (ot.indexOf('advanced') !== -1 || ot.indexOf('خيارات متقدمة') !== -1 || ot.indexOf('متقدمة') !== -1) {
                                        advOpt = opts[m];
                                        break;
                                    }
                                    if (ot.indexOf('higher picture quality') !== -1 || ot.indexOf('جودة صورة أعلى') !== -1 || ot.indexOf('جودة أعلى') !== -1) {
                                        higherPicOpt = opts[m];
                                    }
                                }

                                if (advOpt && typeof advOpt.click === 'function') {
                                    advOpt.click();
                                    setTimeout(function() {
                                        if (window.__ytAutoRunId !== RUN_ID || done) {
                                            domInProgress = false;
                                            return;
                                        }
                                        var advOpts = findMenuItems();
                                        var advPick = pickBestResolutionOption(advOpts);
                                        if (advPick.opt && typeof advPick.opt.click === 'function') {
                                            domPickedRes = advPick.res;
                                            qualityAppliedAt = Date.now();
                                            advPick.opt.click();
                                        } else if (higherPicOpt && typeof higherPicOpt.click === 'function') {
                                            higherPicOpt.click();
                                        }
                                        setTimeout(function() {
                                            closeAnyOpenMenus();
                                            nudgeBufferFlush(player, video);
                                            domInProgress = false;
                                        }, 350);
                                    }, 400);
                                } else if (higherPicOpt && typeof higherPicOpt.click === 'function') {
                                    qualityAppliedAt = Date.now();
                                    higherPicOpt.click();
                                    setTimeout(function() {
                                        closeAnyOpenMenus();
                                        nudgeBufferFlush(player, video);
                                        domInProgress = false;
                                    }, 350);
                                } else {
                                    closeAnyOpenMenus();
                                    domInProgress = false;
                                }
                            }, 420);
                        }, 400);
                    }, 300);
                } catch (e) {
                    domInProgress = false;
                }
            }

            function hideTransientOverlays() {
                try {
                    window.scrollTo(0, 0);
                    closeAnyOpenMenus();
                } catch (e) {}
            }

            function ensureVideoPlaying(player, video, elapsed) {
                try {
                    if (video.paused || (player && player.classList.contains('unstarted-mode'))) {
                        if (typeof player.playVideo === 'function') player.playVideo();
                        var p = video.play();
                        if (p && typeof p.catch === 'function') p.catch(function() {});
                        if (elapsed > 1200) {
                            var playBtn = document.querySelector(
                                '.ytp-large-play-button, button.ytp-play-button[aria-label*="Play"], button.ytp-play-button[aria-label*="تشغيل"], button[aria-label*="Play video"], button[aria-label*="تشغيل الفيديو"], .player-controls-content button[aria-label*="Play"], .player-controls-content button[aria-label*="تشغيل"]'
                            );
                            if (playBtn && typeof playBtn.click === 'function') {
                                playBtn.click();
                            }
                        }
                    }
                } catch (e) {}
            }

            function applyQualityAndNudge(player, video, q) {
                try {
                    var qPayload = JSON.stringify({ data: q, expiration: Date.now() + 86400000, creation: Date.now() });
                    if (window.localStorage) window.localStorage.setItem('yt-player-quality', qPayload);
                    if (window.sessionStorage) window.sessionStorage.setItem('yt-player-quality', qPayload);
                } catch (e) {}
                try {
                    if (typeof player.setPlaybackQualityRange === 'function') {
                        player.setPlaybackQualityRange(q, q);
                    }
                    if (typeof player.setPlaybackQuality === 'function') {
                        player.setPlaybackQuality(q);
                    }
                } catch (e) {}
                nudgeBufferFlush(player, video);
            }

            notifyProgress('loading', 'جاري فتح وتشغيل الفيديو...');

            window.__ytAutoTimer = setInterval(function() {
                if (window.__ytAutoRunId !== RUN_ID || done) {
                    clearInterval(window.__ytAutoTimer);
                    window.__ytAutoTimer = null;
                    return;
                }

                var elapsed = Date.now() - startTime;
                var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                var video = document.querySelector('video.html5-main-video') || document.querySelector('video');

                var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                if (isAd) {
                    notifyProgress('ad', 'جاري تخطي الإعلان...');
                    if (elapsed > 25000) {
                        finish(false, 'تعذر تخطي الإعلان', 0, 0);
                    }
                    return;
                }

                if (!player || !video) {
                    if (elapsed > 20000) {
                        finish(false, 'لم يتم العثور على مشغل الفيديو', 0, 0);
                    }
                    return;
                }

                ensureVideoPlaying(player, video, elapsed);

                var live = isLiveStream(player);
                if (live && !video.paused && video.readyState >= 2 && !isNearLiveEdge(player, video) &&
                    (Date.now() - lastLiveSyncAt) > 1200 && liveSyncAttempts < 6) {
                    lastLiveSyncAt = Date.now();
                    liveSyncAttempts++;
                    notifyProgress('loading', 'الانتقال إلى التوقيت المباشر الحالي للبث...');
                    jumpToLiveEdge(player, video);
                }

                var vr = video.getBoundingClientRect();
                var videoVisible = vr.width >= 80 && vr.height >= 45 && !player.classList.contains('unstarted-mode');

                // إعادة فحص أعلى جودة متاحة إذا لم تتوفر بعد أو تم اختيار جودة أعلى لاحقاً
                var bestNow = pickHighestQuality(player);
                if (bestNow && (!requestedQuality || (QUALITY_RANK[bestNow] || 0) > (QUALITY_RANK[requestedQuality] || 0))) {
                    requestedQuality = bestNow;
                    qualityAppliedAt = Date.now();
                    notifyProgress('raising', 'رفع الدقة إلى ' + (QUALITY_LABELS[bestNow] || bestNow) + '...');
                    applyQualityAndNudge(player, video, bestNow);
                } else if (!requestedQuality && elapsed > 2800) {
                    notifyProgress('raising', 'رفع الدقة من قائمة الجودة...');
                    tryDomQualityMenu(player, video);
                }

                if (requestedQuality || domPickedRes > 0) {
                    var curQ = '';
                    try {
                        if (typeof player.getPlaybackQuality === 'function') {
                            curQ = player.getPlaybackQuality() || '';
                        }
                    } catch (e) {}

                    var vh = video.videoHeight || 0;
                    var vw = video.videoWidth || 0;
                    var effectiveRes = Math.max(vh, Math.round(vw * 9 / 16));
                    var minTargetH = Math.max(
                        requestedQuality ? (QUALITY_MIN_HEIGHT[requestedQuality] || 0) : 0,
                        domPickedRes || 0
                    );
                    var curRank = QUALITY_RANK[curQ] || 0;
                    var reqRank = requestedQuality ? (QUALITY_RANK[requestedQuality] || 0) : 0;
                    var sinceApplied = qualityAppliedAt > 0 ? (Date.now() - qualityAppliedAt) : elapsed;
                    var decoded = Number(video.webkitDecodedFrameCount || 0);

                    var strictPixelMatch = (minTargetH > 0 && effectiveRes >= minTargetH);
                    var apiRankMatch = (reqRank > 0 && curRank >= reqRank && effectiveRes >= Math.min(minTargetH, 720));
                    // إذا حدّت WebView على 1080p/1440p لفيديوهات 4K، نقبل >= 1080p بعد 6.5 ثوانٍ من المحاولة
                    var cappedHighResMatch = (sinceApplied > 6500 && minTargetH > 1080 && effectiveRes >= 1080 && (curRank >= 6 || domAttempts >= 1));
                    var qualityMatches = strictPixelMatch || apiRankMatch || cappedHighResMatch;

                    var liveReady = !live || isNearLiveEdge(player, video) || liveSyncAttempts >= 5;
                    var frameReady = videoVisible && liveReady && video.readyState >= 3 && !video.seeking && !video.paused && !video.ended && vw > 0 && vh > 0 && video.currentTime > 0.3;

                    if (qualityMatches && frameReady) {
                        if (confirmCount === 0) {
                            firstConfirmPlayTime = video.currentTime;
                            firstConfirmDecodedFrames = decoded;
                        }
                        confirmCount++;
                        var activeResLabel = effectiveRes >= 2160 ? '2160p 4K' :
                            (effectiveRes >= 1440 ? '1440p 2K' :
                            (effectiveRes >= 1080 ? '1080p HD' :
                            (effectiveRes >= 720 ? '720p HD' : (QUALITY_LABELS[curQ] || (vh + 'p')))));
                        notifyProgress('verifying', 'تحديث الفيديو وظهور الدقة ' + activeResLabel + ' (' + confirmCount + '/5)...');

                        var timeProgressed = (video.currentTime - firstConfirmPlayTime) >= 1.8;
                        var framesProgressed = (decoded === 0) || (decoded >= firstConfirmDecodedFrames + 8);

                        // انتظار ~2 ثانية مع تقدم فعلي للإطارات بعد ارتفاع الدقة للتأكد من ثبات الدقة المطلوبة
                        if (confirmCount >= 5 && timeProgressed && framesProgressed) {
                            hideTransientOverlays();
                            finish(true, activeResLabel, vw, vh);
                        }
                    } else {
                        confirmCount = 0;
                        firstConfirmPlayTime = -1;
                        firstConfirmDecodedFrames = 0;
                        if (requestedQuality && sinceApplied > 1800 && seekNudgeCount === 0) {
                            applyQualityAndNudge(player, video, requestedQuality);
                        }
                        if (sinceApplied > 2500) {
                            notifyProgress('raising', 'تثبيت أعلى دقة (' + (vh > 0 ? (vh + 'p حالياً') : 'جاري التحميل') + ')...');
                            tryDomQualityMenu(player, video);
                        }
                        if (elapsed > 30000) {
                            if (videoVisible && video.readyState >= 3 && !video.paused && vw > 0 && vh > 0 && video.currentTime > 0.3) {
                                var fallbackLabel = effectiveRes > 0 ? (effectiveRes + 'p') : (QUALITY_LABELS[curQ] || requestedQuality || 'auto');
                                var okFallback = (minTargetH > 0 && effectiveRes >= minTargetH) ||
                                    (minTargetH >= 1080 && effectiveRes >= 1080) ||
                                    (reqRank > 0 && curRank >= reqRank);
                                hideTransientOverlays();
                                finish(okFallback, okFallback ? fallbackLabel : ('تعذر رفع الدقة لأعلى جودة (' + vh + 'p)'), vw, vh);
                            } else {
                                finish(false, 'تعذر تشغيل الفيديو أو تحديث الدقة', vw, vh);
                            }
                        }
                    }
                } else if (elapsed > 28000) {
                    var ready = videoVisible && video.readyState >= 3 && !video.paused && video.videoWidth > 0 && video.videoHeight > 0 && video.currentTime > 0.3;
                    if (ready) {
                        var effH = Math.max(video.videoHeight, Math.round(video.videoWidth * 9 / 16));
                        hideTransientOverlays();
                        finish(effH >= 720, video.videoHeight + 'p', video.videoWidth, video.videoHeight);
                    } else {
                        finish(false, 'تعذر تشغيل الفيديو أو تحديد الدقة', 0, 0);
                    }
                }
            }, 400);
        })();
    """.trimIndent()
}
