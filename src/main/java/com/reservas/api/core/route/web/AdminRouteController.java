package com.reservas.api.core.route.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.core.route.service.RouteService;
import com.reservas.api.core.route.web.dto.CreateRouteRequest;
import com.reservas.api.core.route.web.dto.RouteResponse;
import com.reservas.api.core.route.web.dto.UpdateRouteRequest;

import jakarta.validation.Valid;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
@RequestMapping("/api/v1/admin/routes")
public class AdminRouteController {

    private final RouteService routes;

    public AdminRouteController(RouteService routes) {
        this.routes = routes;
    }

    @GetMapping
    public List<RouteResponse> list() {
        return routes.list().stream().map(RouteResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RouteResponse create(@Valid @RequestBody CreateRouteRequest request) {
        return RouteResponse.from(routes.create(request.toDetails()));
    }

    @PutMapping("/{routeId}")
    public RouteResponse update(@PathVariable Long routeId, @Valid @RequestBody UpdateRouteRequest request) {
        return RouteResponse.from(routes.update(routeId, request.toDetails(), request.active()));
    }
}
