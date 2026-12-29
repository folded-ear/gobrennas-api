package com.brennaswitzer.cookbook.web;

import com.brennaswitzer.cookbook.config.AppProperties;
import com.brennaswitzer.cookbook.util.WithAliceBobEve;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@WithAliceBobEve(authentication = false)
class ErrorPageTest {

    @Autowired WebApplicationContext context;
    @Autowired AppProperties appProperties;

    @ParameterizedTest
    @CsvSource({
            "404, Not Found",
            "500, Server Error" })
    void linksToTheSite(int status, String title) throws Exception {
        String html = MockMvcBuilders.webAppContextSetup(context)
                .build()
                .perform(get("/error")
                                 .accept(MediaType.TEXT_HTML)
                                 .requestAttr(RequestDispatcher.ERROR_STATUS_CODE,
                                              status))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String url = appProperties.getPublicUrl();
        assertTrue(html.contains("<h1>" + title + "</h1>"), html);
        assertTrue(html.contains("<a href=\"%s\">%s</a>".formatted(url, url)),
                   html);
        assertTrue(html.contains("</html>"), html);
    }

}
