package pt.ua.deti.tqs.p11.e2e.support;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.microsoft.playwright.APIRequest;
import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.RequestOptions;
import java.util.Map;

/**
 * Calls the REST API of the stack under test, through the same origin as the browser (/api). Used
 * only to prepare data before a journey; the journey itself goes through the web UI. Any answer
 * other than 2xx fails the test at once, with the status and the body, so a broken setup is never
 * mistaken for a broken page.
 */
public final class ApiClient {

  private final APIRequestContext request;

  public ApiClient(Playwright playwright) {
    this.request =
        playwright
            .request()
            .newContext(new APIRequest.NewContextOptions().setBaseURL(E2eSettings.baseUrl()));
  }

  /** Logs in and returns the access token. */
  public String logIn(String email, String password) {
    return logInGrant(email, password).get("accessToken").getAsString();
  }

  /** Logs in and returns the whole grant, with the userId and accessToken the web UI keeps. */
  public JsonObject logInGrant(String email, String password) {
    return post("/auth/login", null, Map.of("email", email, "password", password))
        .getAsJsonObject();
  }

  public JsonElement get(String path, String token) {
    return send("GET", path, token, null);
  }

  public JsonElement post(String path, String token, Object body) {
    return send("POST", path, token, body);
  }

  public JsonElement patch(String path, String token, Object body) {
    return send("PATCH", path, token, body);
  }

  /** Shortcut for the common case: a POST that answers with one JSON object. */
  public JsonObject create(String path, String token, Object body) {
    return post(path, token, body).getAsJsonObject();
  }

  private JsonElement send(String method, String path, String token, Object body) {
    RequestOptions options = RequestOptions.create().setMethod(method);
    if (token != null) {
      options.setHeader("Authorization", "Bearer " + token);
    }
    if (body != null) {
      options.setData(body);
    }
    APIResponse response = request.fetch("/api" + path, options);
    String text = response.text();
    if (!response.ok()) {
      throw new IllegalStateException(
          method + " /api" + path + " failed with HTTP " + response.status() + ": " + text);
    }
    return text.isBlank() ? JsonParser.parseString("{}") : JsonParser.parseString(text);
  }
}
