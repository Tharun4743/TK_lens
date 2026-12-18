package com.tklens.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@Controller
public class UiController {

    @GetMapping("/")
    public String showroom(Model model) {
        model.addAttribute("appName", "TK Lens");
        return "index";
    }

    @GetMapping("/invoice/{id}")
    public String invoice(@PathVariable Long id, Model model) {
        model.addAttribute("orderId", id);
        return "invoice";
    }
}