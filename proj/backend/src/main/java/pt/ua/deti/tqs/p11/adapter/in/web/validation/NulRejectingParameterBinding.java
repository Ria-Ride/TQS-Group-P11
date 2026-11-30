package pt.ua.deti.tqs.p11.adapter.in.web.validation;

import java.beans.PropertyEditorSupport;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;

/**
 * KAN-735: request parameters, path variables and headers read as String are refused when they have
 * a NUL character, for every controller. JSON bodies are covered by NulRejectingStringDeserializer.
 * Spring reports the refusal as a type mismatch on that parameter, which ApiExceptionHandler turns
 * into a 400 on it.
 */
@ControllerAdvice
class NulRejectingParameterBinding {

  @InitBinder
  void rejectNulCharacters(WebDataBinder binder) {
    binder.registerCustomEditor(String.class, new NulRejectingStringEditor());
  }

  private static final class NulRejectingStringEditor extends PropertyEditorSupport {

    @Override
    public void setAsText(String text) {
      setValue(NulCharacterException.requireNoNul(text));
    }
  }
}
