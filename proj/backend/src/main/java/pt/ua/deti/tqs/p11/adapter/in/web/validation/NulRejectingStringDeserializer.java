package pt.ua.deti.tqs.p11.adapter.in.web.validation;

import org.springframework.boot.jackson.JacksonComponent;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.jdk.StringDeserializer;

/**
 * KAN-735: every string in a JSON body is refused when it has a NUL character, so no endpoint can
 * pass one on to the database. Spring Boot registers it on the JSON mapper of Spring MVC for every
 * String (fields, lists, map values, nested objects); the value is read by Jackson's own
 * StringDeserializer first, so everything else behaves as before. The JsonMappers the telemetry
 * builds for itself do not use it.
 */
@JacksonComponent
public class NulRejectingStringDeserializer extends StringDeserializer {

  @Override
  public String deserialize(JsonParser p, DeserializationContext ctxt) {
    return NulCharacterException.requireNoNul(super.deserialize(p, ctxt));
  }
}
