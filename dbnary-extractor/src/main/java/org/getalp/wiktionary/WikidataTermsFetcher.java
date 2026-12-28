package org.getalp.wiktionary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.apache.http.Header;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fetches the English label, English description and enwiki sitelink of Wikidata items with the
 * {@code wbgetentities} action API.
 *
 * <p>
 * Follows Wikimedia's rules for unauthenticated clients: a descriptive User-Agent, one request at a
 * time with a pause between requests (at most ~120 requests/minute, the limit is 200), 50 ids per
 * request, {@code maxlag}, and {@code Retry-After} on 429/503/maxlag.
 * </p>
 *
 * @see <a href="https://www.mediawiki.org/wiki/API:Etiquette">API:Etiquette</a>
 * @see <a href="https://www.mediawiki.org/wiki/Wikimedia_APIs/Rate_limits">Rate limits</a>
 */
public class WikidataTermsFetcher implements AutoCloseable {
  private static final Logger log = LoggerFactory.getLogger(WikidataTermsFetcher.class);

  private static final int BATCH_SIZE = 50;
  private static final int MAX_ATTEMPTS = 5;

  public record Terms(String label, String enwiki, String description) {}

  private final ObjectMapper mapper = new ObjectMapper();
  private final CloseableHttpClient client = HttpClientBuilder.create().setUserAgent(WikimediaPageFetcher.USER_AGENT).disableCookieManagement().build();
  private final String apiUrl;
  private final long pauseMillis;
  private final long initialBackoffMillis;

  public WikidataTermsFetcher() {
    this("https://www.wikidata.org/w/api.php", 500L, 5000L);
  }

  // Visible for testing: a local stub server and short timings.
  static WikidataTermsFetcher forTesting(String apiUrl) {
    return new WikidataTermsFetcher(apiUrl, 0L, 10L);
  }

  private WikidataTermsFetcher(String apiUrl, long pauseMillis, long initialBackoffMillis) {
    this.apiUrl = apiUrl;
    this.pauseMillis = pauseMillis;
    this.initialBackoffMillis = initialBackoffMillis;
  }

  /**
   * @return the terms of the given items, keyed by the requested id (a redirected id gets the terms
   *         of its target). Missing items are absent from the result.
   */
  public Map<String, Terms> fetch(Collection<String> qids) throws IOException {
    List<String> ids = new ArrayList<>(qids);
    Map<String, Terms> result = new TreeMap<>();
    for (int i = 0; i < ids.size(); i += BATCH_SIZE) {
      if (i > 0) {
        sleep(pauseMillis);
      }
      List<String> batch = ids.subList(i, Math.min(i + BATCH_SIZE, ids.size()));
      log.debug("Fetching Wikidata terms for ids {} to {} of {}", i, i + batch.size(), ids.size());
      JsonNode root = queryWithRetries(String.join("|", batch));
      Map<String, String> requestedBy = new HashMap<>();
      for (JsonNode r : root.path("redirects")) {
        requestedBy.put(r.path("to").asText(), r.path("from").asText());
      }
      for (Iterator<Map.Entry<String, JsonNode>> it = root.path("entities").fields(); it.hasNext();) {
        Map.Entry<String, JsonNode> e = it.next();
        JsonNode entity = e.getValue();
        if (entity.has("missing")) {
          continue;
        }
        String id = requestedBy.getOrDefault(e.getKey(), e.getKey());
        result.put(id, new Terms(label(entity), text(entity.at("/sitelinks/enwiki/title")), text(entity.at("/descriptions/en/value"))));
      }
    }
    return result;
  }

  // Wikibase falls back from en to the "mul" (default for all languages) label, used for many names
  private static String label(JsonNode entity) {
    String en = text(entity.at("/labels/en/value"));
    return null != en ? en : text(entity.at("/labels/mul/value"));
  }

  private static String text(JsonNode n) {
    return n.isMissingNode() ? null : n.asText();
  }

  private JsonNode queryWithRetries(String ids) throws IOException {
    long backoff = initialBackoffMillis;
    for (int attempt = 1;; attempt++) {
      Long retryAfter;
      try {
        HttpGet request = new HttpGet(
            new URIBuilder(apiUrl).addParameter("action", "wbgetentities").addParameter("ids", ids).addParameter("props", "labels|descriptions|sitelinks")
                .addParameter("languages", "en|mul").addParameter("sitefilter", "enwiki").addParameter("format", "json").addParameter("maxlag", "5").build());
        try (CloseableHttpResponse response = client.execute(request)) {
          int status = response.getStatusLine().getStatusCode();
          String body = null == response.getEntity() ? "" : EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
          retryAfter = retryAfterMillis(response.getFirstHeader("Retry-After"));
          if (status == 200) {
            JsonNode root = mapper.readTree(body);
            JsonNode error = root.get("error");
            if (null == error) {
              return root;
            }
            if (!"maxlag".equals(error.path("code").asText())) {
              throw new IOException("Wikidata API error: " + error);
            }
            log.warn("Wikidata API is lagged (attempt {}/{})", attempt, MAX_ATTEMPTS);
          } else if (status == 429 || status == 503) {
            log.warn("Wikidata API answered {} (attempt {}/{})", status, attempt, MAX_ATTEMPTS);
          } else {
            throw new IOException("Wikidata API answered HTTP " + status + ": " + body);
          }
        }
      } catch (URISyntaxException e) {
        throw new IOException("Could not build the Wikidata API URI", e);
      }
      if (attempt == MAX_ATTEMPTS) {
        throw new IOException("Wikidata API still unavailable after " + MAX_ATTEMPTS + " attempts");
      }
      sleep(null == retryAfter ? backoff : retryAfter);
      backoff *= 2;
    }
  }

  private static Long retryAfterMillis(Header h) {
    if (null == h) {
      return null;
    }
    try {
      return Long.parseLong(h.getValue().trim()) * 1000L;
    } catch (NumberFormatException e) {
      return null; // an HTTP date: fall back to the exponential backoff
    }
  }

  private static void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  @Override
  public void close() throws IOException {
    client.close();
  }
}
