package org.example.backend;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaWebController {

    @GetMapping(value = {
            "/menu",
            "/booking",
            "/admin",
            "/inventory",
            "/pos",
            "/kitchen"
    })
    public String forwardSpaRoutes() {
        return "forward:/index.html";
    }
}

