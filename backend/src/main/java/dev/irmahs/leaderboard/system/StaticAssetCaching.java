package dev.irmahs.leaderboard.system;

import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Lets browsers and Cloudflare keep the Angular build's scripts, stylesheets and fonts for a
 * year. Their names carry a hash of their content (main-SPR2FZAU.js), so a new build has new
 * names and nothing stale is ever served. Everything else (index.html, the translations, the
 * favicons) keeps Spring Security's no-cache, so a deploy shows at once.
 */
@Configuration
class StaticAssetCaching implements WebMvcConfigurer {

    static final CacheControl FOREVER =
            CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/*.js", "/*.css")
                .addResourceLocations("classpath:/static/")
                .setCacheControl(FOREVER);
        registry.addResourceHandler("/media/**")
                .addResourceLocations("classpath:/static/media/")
                .setCacheControl(FOREVER);
    }
}
