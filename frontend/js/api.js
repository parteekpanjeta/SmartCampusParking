/* API client: every call goes to the Java backend on the same origin. */
(function () {
  'use strict';

  class ApiError extends Error {
    constructor(status, message, data) {
      super(message);
      this.name = 'ApiError';
      this.status = status;
      this.data = data || null;
    }
  }

  function toQuery(params) {
    const parts = [];
    Object.keys(params || {}).forEach(function (key) {
      const value = params[key];
      if (value !== undefined && value !== null && String(value).trim() !== '') {
        parts.push(encodeURIComponent(key) + '=' + encodeURIComponent(String(value).trim()));
      }
    });
    return parts.length ? '?' + parts.join('&') : '';
  }

  async function request(method, url, body) {
    const options = {
      method: method,
      credentials: 'same-origin',
      headers: { 'X-Requested-With': 'fetch', 'Accept': 'application/json' }
    };
    if (body !== undefined) {
      options.headers['Content-Type'] = 'application/json';
      options.body = JSON.stringify(body);
    }

    let response;
    try {
      response = await fetch(url, options);
    } catch (e) {
      throw new ApiError(0, 'Cannot reach the server. Check that it is running.');
    }

    let data = null;
    const text = await response.text();
    if (text) {
      try { data = JSON.parse(text); } catch (e) { data = null; }
    }

    if (response.status === 401 && !/login\.html$/.test(location.pathname)) {
      location.href = 'login.html';
      throw new ApiError(401, 'Please log in.');
    }
    if (!response.ok) {
      const message = (data && data.error) || ('Request failed (' + response.status + ').');
      throw new ApiError(response.status, message, data);
    }
    return data;
  }

  window.Api = {
    ApiError: ApiError,
    get: function (url, params) { return request('GET', url + toQuery(params)); },
    post: function (url, body) { return request('POST', url, body === undefined ? {} : body); },
    put: function (url, body) { return request('PUT', url, body); },
    del: function (url) { return request('DELETE', url); }
  };
})();
