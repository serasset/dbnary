package org.getalp.dbnary;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.junit.jupiter.api.Test;

class PropertyObjectPairTest {

  @Test
  void stableHashCodeMatchesJena4FormIds() {
    Model m = ModelFactory.createDefaultModel();
    String olia = "http://purl.org/olia/olia.owl#";
    Set<PropertyObjectPair> properties = Set.of(PropertyObjectPair.get(m.createProperty(olia + "hasCase"), m.createResource(olia + "GenitiveCase")),
        PropertyObjectPair.get(m.createProperty(olia + "hasNumber"), m.createResource(olia + "Singular")),
        PropertyObjectPair.get(m.createProperty("http://www.w3.org/ns/lemon/ontolex#writtenRep"), m.createLiteral("Hallos", "de")));
    // value of the same HashSet<SimpleImmutableEntry>.hashCode() computed with Jena 4.10
    assertEquals(510468186, properties.stream().mapToInt(PropertyObjectPair::stableHashCode).sum());
  }
}
