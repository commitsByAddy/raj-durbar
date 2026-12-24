package uk.co.rajdurbar.api.booking;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The HTML body of a guest email, in the colours of the website.
 *
 * <p>Email clients (Outlook in particular) ignore most CSS. Thus, the layout
 * uses tables, inline styles and the old bgcolor attributes.
 *
 * <p>The Gmail app on iPhone changes the colours in dark mode: light colours
 * become dark, and dark colours become light. It does not change images. Thus,
 * the maroon header is an image, and the rest is light, so that it becomes a
 * normal dark email in dark mode.
 *
 * <p>All text is HTML-escaped. The guest name and the staff note come from
 * people, so they must never be read as HTML.
 */
final class EmailHtml {

    // Colours from web/src/styles/global.css.
    private static final String MAROON = "#3d0f17";
    private static final String GOLD = "#e8c878";
    private static final String CREAM = "#fff8ea";
    private static final String BORDER = "#e6d3a8";
    /** Light page around the card. In a client's dark mode it turns dark, not pink. */
    private static final String PAGE = "#f3ece0";
    private static final String MUTED = "#6b4a50";

    /**
     * The website address where the header image is (web/public/email/header.png).
     * The HTML has this token. BookingService puts the address of the environment
     * in its place (app.email.asset-base-url).
     */
    static final String ASSET_BASE = "{{assetBase}}";

    private static final String SERIF = "Georgia, 'Times New Roman', serif";
    private static final String SANS = "Arial, Helvetica, sans-serif";

    private static final String PHONE_LINK = "tel:" + BookingEmails.PHONE.replace(" ", "");
    private static final String SITE = "https://rajdurbar.co.uk";

    private EmailHtml() {}

    static String render(String subject, String greeting, List<BookingEmails.Block> blocks) {
        StringBuilder body = new StringBuilder();
        body.append(paragraph(greeting));
        for (BookingEmails.Block b : blocks) {
            body.append(switch (b) {
                case BookingEmails.Paragraph p -> paragraph(p.text());
                case BookingEmails.Facts f -> facts(f.lines());
                case BookingEmails.Note n -> note(n.message());
            });
        }
        // The first sentence shows as the preview line in most inboxes.
        String preview = blocks.isEmpty() || !(blocks.getFirst() instanceof BookingEmails.Paragraph p) ? "" : p.text();

        // Named values, not positional %s: a wrong order cannot put a colour in the wrong place.
        Map<String, String> v = new LinkedHashMap<>();
        v.put("subject", escape(subject));
        v.put("preview", escape(preview));
        // Stops inboxes filling the rest of the preview line with the body,
        // which starts with the same sentence.
        v.put("previewPad", "&zwnj;&nbsp;".repeat(80));
        v.put("page", PAGE);
        v.put("maroon", MAROON);
        v.put("gold", GOLD);
        v.put("cream", CREAM);
        v.put("muted", MUTED);
        v.put("serif", SERIF);
        v.put("sans", SANS);
        v.put("phoneLink", PHONE_LINK);
        v.put("phone", escape(BookingEmails.PHONE));
        v.put("site", SITE);

        String html = """
                <!DOCTYPE html>
                <html lang="en-GB">
                <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <meta name="color-scheme" content="light">
                <meta name="supported-color-schemes" content="light">
                <title>{subject}</title>
                </head>
                <body style="margin:0;padding:0;background-color:{page};">
                <div style="display:none;mso-hide:all;font-size:1px;line-height:1px;max-height:0;max-width:0;overflow:hidden;opacity:0;color:transparent;">{preview}{previewPad}</div>
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="{page}" style="background-color:{page};">
                <tr><td align="center" style="padding:24px 12px;">
                <table role="presentation" width="600" cellpadding="0" cellspacing="0" border="0" style="width:100%;max-width:600px;">
                <tr><td bgcolor="{maroon}" style="background-color:{maroon};padding:0;line-height:0;font-size:0;">
                <img src="{{assetBase}}/email/header.png" width="600" alt="Raj Durbar · Indian &amp; Nepalese restaurant · New Haw" style="display:block;width:100%;max-width:600px;height:auto;border:0;outline:none;color:{gold};font-family:{serif};font-size:24px;line-height:1.3;">
                </td></tr>
                <tr><td bgcolor="{cream}" style="background-color:{cream};padding:32px;font-family:{sans};font-size:16px;line-height:1.6;color:{maroon};">
                {body}
                <p style="margin:24px 0 0 0;font-family:{serif};font-size:20px;color:{maroon};">Raj Durbar</p>
                </td></tr>
                <tr><td style="padding:24px 32px;font-family:{sans};font-size:13px;line-height:1.6;color:{muted};text-align:center;">
                Raj Durbar &middot; 31 The Broadway, New Haw, Addlestone KT15 3EU<br>
                <a href="{phoneLink}" style="color:{maroon};text-decoration:underline;">{phone}</a> &middot; <a href="{site}" style="color:{maroon};text-decoration:underline;">rajdurbar.co.uk</a><br>
                Reply to this email to contact us.
                </td></tr>
                </table>
                </td></tr>
                </table>
                </body>
                </html>
                """;
        for (Map.Entry<String, String> e : v.entrySet()) {
            html = html.replace("{" + e.getKey() + "}", e.getValue());
        }
        // The body last: guest text (already escaped) must not be searched for tokens.
        return html.replace("{body}", body.toString());
    }

    private static String paragraph(String text) {
        return "<p style=\"margin:0 0 16px 0;\">" + escape(text) + "</p>\n";
    }

    /** The first line (the party size) is bold. */
    private static String facts(List<String> lines) {
        StringBuilder rows = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            String weight = i == 0 ? "bold" : "normal";
            rows.append("<tr><td style=\"padding:4px 0;font-family:").append(SANS)
                    .append(";font-size:16px;font-weight:").append(weight).append(";color:").append(MAROON).append(";\">")
                    .append(escape(lines.get(i))).append("</td></tr>\n");
        }
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"margin:0 0 16px 0;border-left:4px solid " + GOLD + ";\">\n"
                + "<tr><td style=\"padding:12px 16px;background-color:#ffffff;border:1px solid " + BORDER + ";border-left:0;\">\n"
                + "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\">\n"
                + rows
                + "</table>\n</td></tr>\n</table>\n";
    }

    private static String note(String message) {
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" "
                + "style=\"margin:0 0 16px 0;\">\n"
                + "<tr><td style=\"padding:12px 16px;background-color:#ffffff;border:1px dashed " + BORDER + ";\">\n"
                + "<p style=\"margin:0 0 6px 0;font-family:" + SERIF + ";font-size:17px;font-style:italic;color:" + MAROON + ";\">A note from us</p>\n"
                + "<p style=\"margin:0;\">" + escape(message).replace("\n", "<br>\n") + "</p>\n"
                + "</td></tr>\n</table>\n";
    }

    static String escape(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                // Text from people then cannot make a template token ({body}, {{assetBase}}).
                case '{' -> out.append("&#123;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
