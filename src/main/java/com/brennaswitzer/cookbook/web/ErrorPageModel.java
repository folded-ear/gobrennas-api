package com.brennaswitzer.cookbook.web;

import com.brennaswitzer.cookbook.config.AppProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * I supply the model values that error page templates use.
 */
@ControllerAdvice(assignableTypes = ErrorController.class)
public class ErrorPageModel {

    @Autowired
    private AppProperties appProperties;

    @ModelAttribute("publicUrl")
    public String publicUrl() {
        return appProperties.getPublicUrl();
    }

}
