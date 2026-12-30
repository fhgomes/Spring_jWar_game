package br.com.bnuuy.jwar.server.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

/**
 * What the browser may keep of the screen.
 *
 * /assets/: for a year. Vite puts a hash of the content in each of those names, so a new
 * version asks for new names and never meets an old copy. /icons/: for a day, their names
 * are fixed. index.html, which points at the assets, stays on the no-store default of
 * Spring Security: that is what makes a new version show up at once.
 */
@Configuration
public class StaticAssetsConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
            .addResourceLocations("classpath:/static/assets/")
            .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/icons/**")
            .addResourceLocations("classpath:/static/icons/")
            .setCacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }
}
