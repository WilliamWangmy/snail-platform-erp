package com.snail.archfixture.clean.purchase.infrastructure.web;

import com.snail.archfixture.clean.purchase.api.OrderApi;
import com.snail.archfixture.clean.purchase.application.PurchaseApp;
import org.springframework.web.bind.annotation.Controller;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PurchaseController {

    public PurchaseApp app;

    public OrderApi api;
}

@Controller
class LegacyController {

    public PurchaseApp app;
}
