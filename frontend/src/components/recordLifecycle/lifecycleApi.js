import {
  getFromOpenElisServer,
  postToOpenElisServerFullResponse,
} from "../utils/Utils";
export const lifecycleGet = (path, options = {}) =>
  new Promise((resolve, reject) => {
    getFromOpenElisServer(
      `/rest/record-lifecycle${path}`,
      (body) => {
        if (!body || body.status >= 400)
          reject(new Error(body?.message || "record.lifecycle.unavailable"));
        else resolve(body);
      },
      null,
      options,
    );
  });
export const lifecyclePost = (path, action) =>
  new Promise((resolve, reject) => {
    postToOpenElisServerFullResponse(
      `/rest/record-lifecycle${path}`,
      JSON.stringify(action),
      async (response) => {
        let body = {};
        try {
          body = await response.json();
        } catch (_) {
          /* Generic message below. */
        }
        if (response.ok) resolve(body);
        else reject(new Error(body.message || "record.lifecycle.unavailable"));
      },
    );
  });
