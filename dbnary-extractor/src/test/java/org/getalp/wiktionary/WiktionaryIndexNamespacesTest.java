package org.getalp.wiktionary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.Test;

public class WiktionaryIndexNamespacesTest {

  @Test
  public void namespacesAndPagesAreStoredInTheIndexFile() throws Exception {
    // enough namespaces for the namespace block to span several 4k buffers of the index file
    Map<Integer, String> namespaces = new TreeMap<>();
    namespaces.put(0, "");
    namespaces.put(100, "Appendix");
    namespaces.put(118, "Reconstruction");
    for (int i = 1000; i < 1400; i++) {
      namespaces.put(i, "Espace de noms numéro " + i);
    }
    StringBuilder xml = new StringBuilder("<mediawiki><siteinfo><sitename>Wiktionary</sitename><namespaces>\n");
    namespaces.forEach((k, v) -> xml.append("<namespace key=\"").append(k).append("\" case=\"case-sensitive\">").append(v).append("</namespace>\n"));
    xml.append("</namespaces></siteinfo>\n");
    xml.append("<page><title>Appendix:Glossary</title><revision><text>glossary text</text></revision></page>\n");
    xml.append("<page><title>pencil</title><revision><text>pencil text</text></revision></page>\n");
    xml.append("</mediawiki>\n");

    Path dir = Files.createTempDirectory("wiktionary-index-test");
    Path dump = dir.resolve("dump.xml");
    Files.write(dump, xml.toString().getBytes(StandardCharsets.UTF_16)); // with a BOM, as dbnary dumps
    try {
      WiktionaryIndex built = new WiktionaryIndex(dump);
      assertEquals(namespaces, built.getSiteNamespaces());
      built.close();

      WiktionaryIndex loaded = new WiktionaryIndex(dump); // reads the .idx file
      assertEquals(namespaces, loaded.getSiteNamespaces());
      assertEquals("glossary text", loaded.getTextOfPage("Appendix:Glossary"));
      assertEquals("pencil text", loaded.getTextOfPage("pencil"));
      loaded.close();

      try (Stream<Path> files = Files.list(dir)) {
        assertTrue(files.allMatch(p -> p.equals(dump) || p.equals(WiktionaryIndex.indexFile(dump))));
      }
    } finally {
      try (Stream<Path> files = Files.list(dir)) {
        files.forEach(p -> p.toFile().delete());
      }
      Files.delete(dir);
    }
  }
}
