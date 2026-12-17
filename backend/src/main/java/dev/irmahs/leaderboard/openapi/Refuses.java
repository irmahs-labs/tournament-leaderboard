package dev.irmahs.leaderboard.openapi;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * When an endpoint refuses, for the API's OpenAPI description: only what's particular to it, as
 * {@link OpenApiConfig} adds the refusals every endpoint shares. Unlike springdoc's
 * {@code @ApiResponse}, it leaves the endpoint's own answer in the description.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(Refuses.All.class)
public @interface Refuses {

    /** The HTTP status, such as 409. */
    int status();

    /** When that happens. */
    String when();

    /** Holds several of them. */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @interface All {
        Refuses[] value();
    }
}
