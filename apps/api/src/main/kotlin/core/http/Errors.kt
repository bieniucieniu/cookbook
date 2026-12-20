package com.bieniucieniu.cookbook.core.http

import io.micronaut.context.annotation.Replaces
import io.micronaut.context.annotation.Requires
import io.micronaut.core.convert.exceptions.ConversionErrorException
import io.micronaut.data.exceptions.DataAccessException
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.annotation.Produces
import io.micronaut.http.server.exceptions.ExceptionHandler
import io.micronaut.serde.annotation.Serdeable
import io.r2dbc.spi.R2dbcException
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory

@Serdeable
data class ErrorBody(val errors: List<String>)

open class ApiException(
    val status: HttpStatus,
    val errors: List<String>,
    cause: Throwable? = null,
) : RuntimeException(errors.joinToString("; "), cause)

fun notFound(label: String): ApiException = ApiException(HttpStatus.NOT_FOUND, listOf("$label not found"))

fun forbidden(): ApiException = ApiException(HttpStatus.FORBIDDEN, listOf("forbidden"))

fun notAnInteger(name: String): ApiException = ApiException(HttpStatus.BAD_REQUEST, listOf("$name must be an integer"))

fun workosNotConfigured(): ApiException =
    ApiException(HttpStatus.SERVICE_UNAVAILABLE, listOf("workos is not configured"))

/** Postgres SQLSTATE of the first R2DBC error in the cause chain. */
private fun sqlState(error: Throwable): String? =
    generateSequence(error) { it.cause.takeIf { cause -> cause !== it } }
        .filterIsInstance<R2dbcException>()
        .firstNotNullOfOrNull { it.sqlState }

/** Turns unique (23505) and foreign key (23503) violations into 409s. Anything else passes through. */
internal fun mapSql(error: Throwable): Throwable {
    if (error is ApiException) return error
    return when (sqlState(error)) {
        "23505" -> ApiException(HttpStatus.CONFLICT, listOf("conflict: duplicate value"))
        "23503" -> ApiException(HttpStatus.CONFLICT, listOf("conflict: foreign key"))
        else -> error
    }
}

/** Runs a database call with SQL errors mapped, so REST routes and MCP tools see the same [ApiException]. */
internal suspend fun <T> mapped(block: suspend () -> T): T =
    try {
        block()
    } catch (error: Throwable) {
        throw mapSql(error)
    }

private fun respond(error: ApiException): HttpResponse<ErrorBody> =
    HttpResponse.status<ErrorBody>(error.status).body(ErrorBody(error.errors))

@Produces
@Singleton
@Requires(classes = [ApiException::class, ExceptionHandler::class])
class ApiExceptionHandler : ExceptionHandler<ApiException, HttpResponse<ErrorBody>> {
    override fun handle(request: HttpRequest<*>, exception: ApiException): HttpResponse<ErrorBody> = respond(exception)
}

/** A database error that escaped [mapped]: constraint violations still become 409s. */
@Produces
@Singleton
@Requires(classes = [DataAccessException::class, ExceptionHandler::class])
class DataAccessExceptionHandler : ExceptionHandler<DataAccessException, HttpResponse<ErrorBody>> {
    private val log = LoggerFactory.getLogger(DataAccessExceptionHandler::class.java)

    override fun handle(request: HttpRequest<*>, exception: DataAccessException): HttpResponse<ErrorBody> {
        val mapped = mapSql(exception)
        if (mapped is ApiException) return respond(mapped)
        log.error("Database error on {} {}", request.method, request.path, exception)
        return HttpResponse.serverError(ErrorBody(listOf("internal server error")))
    }
}

/** A path or query value that does not convert (for example `/recipes/abc`): same 400 body as [notAnInteger]. */
@Produces
@Singleton
@Replaces(io.micronaut.http.server.exceptions.ConversionErrorHandler::class)
@Requires(classes = [ConversionErrorException::class, ExceptionHandler::class])
class IntegerParamErrorHandler : ExceptionHandler<ConversionErrorException, HttpResponse<ErrorBody>> {
    override fun handle(request: HttpRequest<*>, exception: ConversionErrorException): HttpResponse<ErrorBody> {
        val name = exception.argument.name
        val type = exception.argument.type
        val error = if (type == Long::class.javaObjectType || type == Long::class.javaPrimitiveType ||
            Collection::class.java.isAssignableFrom(type)
        ) {
            notAnInteger(name)
        } else {
            ApiException(
                HttpStatus.BAD_REQUEST,
                listOf(listOfNotNull("$name is invalid", exception.conversionError.cause.message).joinToString(": ")),
            )
        }
        return respond(error)
    }
}
