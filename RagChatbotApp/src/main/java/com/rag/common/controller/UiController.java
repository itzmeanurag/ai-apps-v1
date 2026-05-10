package com.rag.common.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the Thymeleaf chat UI at the root path.
 */
@Controller
public class UiController {

    @GetMapping("/")
    public String index() {
        return "index";
    }
}
