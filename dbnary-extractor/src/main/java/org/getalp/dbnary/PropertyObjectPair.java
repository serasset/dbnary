package org.getalp.dbnary;

import java.io.Serial;
import java.util.AbstractMap.SimpleImmutableEntry;
import java.util.HashMap;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;

public class PropertyObjectPair extends SimpleImmutableEntry<Property, RDFNode> {

  private static final HashMap<Property, HashMap<RDFNode, PropertyObjectPair>> instances = new HashMap<Property, HashMap<RDFNode, PropertyObjectPair>>();
  @Serial
  private static final long serialVersionUID = 8795704085086385116L;

  private PropertyObjectPair(Property p, RDFNode o) {
    super(p, o);
  }

  /**
   * Hash code that does not depend on the Jena version. It reproduces the value Jena 4 gave to
   * {@link #hashCode()}, so that the form URIs built from it stay stable across releases (Jena 5+
   * changed all node hash codes).
   */
  public int stableHashCode() {
    return stableHashCode(getKey()) ^ stableHashCode(getValue());
  }

  private static int stableHashCode(RDFNode n) {
    Object label;
    if (n.isURIResource()) {
      label = n.asResource().getURI();
    } else if (n.isAnon()) {
      label = n.asResource().getId().getLabelString();
    } else {
      // Jena 4 hashed the literal value (the lexical form for strings, whatever the language)
      Literal l = n.asLiteral();
      label = l.getDatatype().isValid(l.getLexicalForm()) ? l.getValue() : l.getLexicalForm();
    }
    return label.hashCode() * 31;
  }

  public Resource getResource() {
    return getValue().asResource();
  }

  public Literal getLiteral() {
    return getValue().asLiteral();
  }

  public static PropertyObjectPair get(Property p, RDFNode o) {
    HashMap<RDFNode, PropertyObjectPair> objects = instances.get(p);

    if (objects == null) {
      synchronized (PropertyObjectPair.class) {
        objects = instances.computeIfAbsent(p, k -> new HashMap<RDFNode, PropertyObjectPair>());
      }
    }

    PropertyObjectPair po = objects.get(o);

    if (po == null) {
      synchronized (PropertyObjectPair.class) {
        po = objects.computeIfAbsent(o, o1 -> new PropertyObjectPair(p, o1));
      }
    }

    return po;
  }

  @Override
  public String toString() {
    StringBuffer str = new StringBuffer().append(this.getKey().getLocalName()).append("-->");
    if (this.getValue() instanceof Resource)
      str.append(this.getResource());
    else
      str.append(this.getValue());

    return str.toString();
  }
}
