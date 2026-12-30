package org.getalp.wiktionary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.getalp.wiktionary.WikidataTermsFetcher.Terms;
import org.junit.After;
import org.junit.Test;

/** Exercises {@link WikidataTermsFetcher} against a local stub server, never the real API. */
public class WikidataTermsFetcherTest {

  private static final String OK = "{\"entities\":{" + "\"Q42985\":{\"id\":\"Q42985\",\"labels\":{\"en\":{\"language\":\"en\",\"value\":\"Ivan Pavlov\"}},"
      + "\"descriptions\":{\"en\":{\"language\":\"en\",\"value\":\"Russian physiologist\"}},"
      + "\"sitelinks\":{\"enwiki\":{\"site\":\"enwiki\",\"title\":\"Ivan Pavlov\"}}},"
      + "\"Q100\":{\"id\":\"Q100\",\"labels\":{\"mul\":{\"language\":\"mul\",\"value\":\"Target\"}}},"
      + "\"Q999999999\":{\"id\":\"Q999999999\",\"missing\":\"\"}}," + "\"redirects\":[{\"from\":\"Q7\",\"to\":\"Q100\"}],\"success\":1}";

  private HttpServer server;
  private final Deque<Object[]> responses = new ArrayDeque<>(); // {status, retryAfter, body}
  private final List<String> queries = new ArrayList<>();
  private final List<String> userAgents = new ArrayList<>();

  @After
  public void stopServer() {
    if (null != server) {
      server.stop(0);
    }
  }

  private String startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    server.createContext("/w/api.php", this::respond);
    server.start();
    return "http://localhost:" + server.getAddress().getPort() + "/w/api.php";
  }

  private void respond(HttpExchange exchange) throws IOException {
    queries.add(exchange.getRequestURI().getQuery());
    userAgents.add(exchange.getRequestHeaders().getFirst("User-Agent"));
    Object[] r = responses.isEmpty() ? new Object[] {200, null, OK} : responses.poll();
    if (null != r[1]) {
      exchange.getResponseHeaders().add("Retry-After", (String) r[1]);
    }
    byte[] bytes = ((String) r[2]).getBytes(StandardCharsets.UTF_8);
    exchange.sendResponseHeaders((Integer) r[0], bytes.length);
    try (OutputStream os = exchange.getResponseBody()) {
      os.write(bytes);
    }
  }

  @Test
  public void fetchesTermsWithAPoliteRequest() throws IOException {
    try (WikidataTermsFetcher fetcher = WikidataTermsFetcher.forTesting(startServer())) {
      Map<String, Terms> terms = fetcher.fetch(List.of("Q42985", "Q7", "Q999999999"));
      assertEquals(new Terms("Ivan Pavlov", "Ivan Pavlov", "Russian physiologist"), terms.get("Q42985"));
      assertEquals(new Terms("Target", null, null), terms.get("Q7")); // redirect stored under the requested id, mul label as fallback
      assertFalse(terms.containsKey("Q100"));
      assertNull(terms.get("Q999999999"));
    }
    String q = queries.get(0);
    assertTrue(q, q.contains("action=wbgetentities") && q.contains("ids=Q42985|Q7|Q999999999") && q.contains("maxlag=5") && q.contains("languages=en|mul")
        && q.contains("sitefilter=enwiki") && q.contains("props=labels|descriptions|sitelinks"));
    assertTrue(userAgents.get(0), userAgents.get(0).startsWith("DBnary/"));
  }

  @Test
  public void sendsAtMostFiftyIdsPerRequest() throws IOException {
    List<String> ids = new ArrayList<>();
    for (int i = 1; i <= 120; i++) {
      ids.add("Q" + i);
    }
    try (WikidataTermsFetcher fetcher = WikidataTermsFetcher.forTesting(startServer())) {
      fetcher.fetch(ids);
    }
    assertEquals(3, queries.size());
  }

  @Test
  public void retriesAfterTooManyRequestsAndMaxlag() throws IOException {
    responses.add(new Object[] {429, "0", "slow down"});
    responses.add(new Object[] {200, "0", "{\"error\":{\"code\":\"maxlag\",\"info\":\"Waiting for a database server\"}}"});
    try (WikidataTermsFetcher fetcher = WikidataTermsFetcher.forTesting(startServer())) {
      assertEquals("Ivan Pavlov", fetcher.fetch(List.of("Q42985")).get("Q42985").label());
    }
    assertEquals(3, queries.size());
  }

  @Test(expected = IOException.class)
  public void failsOnOtherApiErrors() throws IOException {
    responses.add(new Object[] {200, null, "{\"error\":{\"code\":\"no-such-entity\",\"info\":\"bad id\"}}"});
    try (WikidataTermsFetcher fetcher = WikidataTermsFetcher.forTesting(startServer())) {
      fetcher.fetch(List.of("Qbad"));
    }
  }
}
