/* Douyin web bridge injected after every page load. Runs in the page origin,
 * so fetch() uses the real browser cookies/TLS stack and AbogusLib signs each
 * request with the same user agent. No credentials ever leave the WebView. */
(function () {
  'use strict';
  if (window.__douyinBridge) return;

  var API_FAVORITES = 'https://www.douyin.com/aweme/v1/web/im/resource/list/aggregation';
  var API_SELF = 'https://www.douyin.com/aweme/v1/web/user/profile/self/';
  var HOME_ORIGIN = 'https://www.douyin.com';
  var MAX_PAGES = 100;

  function parseJson(text) {
    try { return JSON.parse(text); } catch (e) { return null; }
  }

  function hasSigner() {
    return typeof window.AbogusLib !== 'undefined' &&
      window.AbogusLib &&
      typeof window.AbogusLib.signParams === 'function';
  }

  function signedUrl(url, params) {
    if (!hasSigner()) throw new Error('signer_not_loaded');
    var signed = window.AbogusLib.signParams(params, {
      url: url,
      userAgent: navigator.userAgent
    });
    signed.searchParams.set('a_bogus', signed.aBogus);
    return url + '?' + signed.searchParams.toString();
  }

  async function signedGet(url, params) {
    var fullUrl = signedUrl(url, params);
    var response = await fetch(fullUrl, {
      method: 'GET',
      credentials: 'include',
      cache: 'no-store',
      headers: {
        'Accept': 'application/json, text/plain, */*'
      }
    });
    var text = await response.text();
    return {
      httpStatus: response.status,
      data: parseJson(text),
      preview: text.slice(0, 300)
    };
  }

  function favoriteParams(cursor) {
    return {
      device_platform: 'webapp',
      aid: '1128',
      channel: 'channel_pc_web',
      scenes: 'CUSTOM_STICKER_PAGE',
      custom_cursor: String(cursor),
      custom_page_size: '100',
      version_code: '170400',
      version_name: '17.4.0',
      cookie_enabled: 'true',
      screen_width: '1536',
      screen_height: '864',
      browser_language: 'zh-CN',
      browser_platform: 'Win32',
      browser_name: 'Chrome',
      browser_version: '90.0.4430.212',
      browser_online: 'true',
      engine_name: 'Blink',
      engine_version: '90.0.4430.212',
      os_name: 'Windows',
      os_version: '10',
      cpu_core_num: '12',
      device_memory: '8',
      platform: 'PC',
      msToken: ''
    };
  }

  function failure(error, extra) {
    var payload = { ok: false, error: error };
    if (extra) {
      Object.keys(extra).forEach(function (key) { payload[key] = extra[key]; });
    }
    return JSON.stringify(payload);
  }

  async function checkLogin() {
    try {
      if (location.origin !== HOME_ORIGIN) return failure('wrong_origin');
      var response = await signedGet(API_SELF, {
        device_platform: 'webapp',
        aid: '6383',
        msToken: ''
      });
      if (response.httpStatus !== 200) {
        return failure('http_' + response.httpStatus, { httpStatus: response.httpStatus });
      }
      var data = response.data;
      if (!data || typeof data !== 'object') {
        return failure('bad_response', { httpStatus: response.httpStatus });
      }
      if (data.status_code === 0 && data.user) {
        return JSON.stringify({ ok: true, loggedIn: true, statusCode: 0, account: String(data.user.sec_uid || data.user.uid || "") });
      }
      if (data.status_code === 8 || data.status_code === 0) {
        return JSON.stringify({
          ok: true,
          loggedIn: false,
          statusCode: data.status_code,
          statusMessage: data.status_msg || ''
        });
      }
      return failure('api_error', {
        statusCode: data.status_code,
        statusMessage: data.status_msg || ''
      });
    } catch (e) {
      return failure((e && e.message) || 'check_login_failed');
    }
  }

  async function fetchFavorites(cursor) {
    try {
      if (location.origin !== HOME_ORIGIN) return failure('wrong_origin');
      cursor = String(cursor || '0');
      var response = await signedGet(API_FAVORITES, favoriteParams(cursor));
        if (response.httpStatus !== 200) {
          return failure('http_' + response.httpStatus, { httpStatus: response.httpStatus });
        }
        var data = response.data;
        if (!data || typeof data !== 'object') {
          return failure('bad_response', { httpStatus: response.httpStatus });
        }
        if (data.status_code === 8) {
          return failure('login_required', {
            statusCode: 8,
            statusMessage: data.status_msg || ''
          });
        }
        if (data.status_code !== 0 && typeof data.custom_sticker_page_list === 'undefined') {
          return failure('api_error', {
            statusCode: data.status_code,
            statusMessage: data.status_msg || ''
          });
        }
        var page = data.custom_sticker_page_list;
      var pageExists = !!page;
      if (!page) page = { resources: [] };
      var more = page.has_more != null ? page.has_more : data.has_more;
      var next = page.next_cursor != null ? page.next_cursor : data.next_cursor;
      var completed = page.is_completed != null ? page.is_completed : data.is_completed;
      function flag(value) { return value === true || value === 1 || value === '1' || value === 'true'; }
      var hasMore = more != null ? flag(more) : completed != null ? !flag(completed) :
        (pageExists ? null : false);
      return JSON.stringify({ ok: true, pages: [page], hasMore: hasMore,
        nextCursor: next == null ? null : String(next) });
    } catch (e) {
      return failure((e && e.message) || 'fetch_favorites_failed');
    }
  }

  window.__douyinBridge = {
    checkLogin: checkLogin,
    fetchFavorites: fetchFavorites,
    signerVersion: 'abogus@2.1.1'
  };
})();
