package com.bieniucieniu.cookbook.app

import io.micronaut.runtime.Micronaut
import io.swagger.v3.oas.annotations.OpenAPIDefinition
import io.swagger.v3.oas.annotations.info.Info
import io.swagger.v3.oas.annotations.servers.Server

@OpenAPIDefinition(
    info = Info(title = "Cookbook API", version = "1.0.0"),
    servers = [Server(url = "/")],
)
object Api

fun main(args: Array<String>) {
    Micronaut.build(*args)
        .banner(false)
        .start()
}
