package com.simon.agentcraft.techblog.tool;

import com.simon.agentcraft.security.SafeUrlValidator;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.parser.Parser;

import java.io.IOException;
import java.net.URI;

/**
 * 带 SSRF 防护的 Jsoup 抓取：关闭自动重定向，逐跳通过 {@link SafeUrlValidator} 校验。
 */
final class SafeJsoupFetcher {

    private SafeJsoupFetcher() {
    }

    static Document fetch(String url, String userAgent, int timeoutMs, Parser parser) throws IOException {
        URI current = SafeUrlValidator.validate(url);
        for (int hop = 0; hop <= SafeUrlValidator.MAX_REDIRECTS; hop++) {
            Connection connection = Jsoup.connect(current.toString())
                    .userAgent(userAgent)
                    .timeout(timeoutMs)
                    .followRedirects(false)
                    .ignoreHttpErrors(true);
            if (parser != null) {
                connection.parser(parser);
            }
            Connection.Response response = connection.execute();
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                current = SafeUrlValidator.validateRedirect(current, response.header("Location"));
                continue;
            }
            if (status >= 400) {
                throw new IOException("HTTP " + status + " " + current);
            }
            return response.parse();
        }
        throw new IOException("重定向次数超过 " + SafeUrlValidator.MAX_REDIRECTS);
    }
}
