package com.kadha.store.service;

import com.kadha.store.domain.AppUser;
import com.kadha.store.domain.StoreOrder;
import org.springframework.web.util.HtmlUtils;

/**
 * HTML layouts for the order and welcome emails, following the KADHA email designs.
 * Styles are inline because most email apps ignore style sheets.
 */
final class EmailTemplates {

    private static final String BG = "#f7f3ed";
    private static final String PAPER = "#fdf9f3";
    private static final String PRIMARY = "#541424";
    private static final String GOLD = "#775a19";
    private static final String INK = "#1c1c18";
    private static final String MUTED = "#534345";
    private static final String LINE = "#d8c1c3";
    private static final String SERIF = "'Playfair Display', Georgia, 'Times New Roman', serif";
    private static final String SANS = "'Plus Jakarta Sans', Arial, Helvetica, sans-serif";
    private static final String CAPS = "font-size:11px;letter-spacing:0.15em;text-transform:uppercase;font-weight:600;";

    private EmailTemplates() {}

    private static String esc(Object value) {
        return HtmlUtils.htmlEscape(String.valueOf(value));
    }

    static String order(StoreOrder o, String storeName, String siteUrl, String heroUrl) {
        StringBuilder items = new StringBuilder();
        o.getLines().forEach(l -> items
                .append("<tr><td style=\"padding:12px 0;vertical-align:top;\">")
                .append("<div style=\"font-family:").append(SERIF).append(";font-size:18px;font-weight:600;color:").append(INK).append(";\">")
                .append(esc(l.getName())).append("</div>")
                .append("<div style=\"margin-top:4px;font-size:12px;color:").append(MUTED).append(";\">× ").append(l.getQty()).append("</div>")
                .append("</td><td align=\"right\" style=\"padding:12px 0;vertical-align:top;font-size:15px;color:").append(INK)
                .append(";white-space:nowrap;\">").append(EmailService.rupees(l.getPrice() * l.getQty())).append("</td></tr>"));

        String discount = o.getDiscount() > 0
                ? row("Coupon " + esc(o.getCouponCode()), "−" + EmailService.rupees(o.getDiscount()))
                : "";
        String gift = o.getGiftWrap() > 0 ? row("Gift wrap", EmailService.rupees(o.getGiftWrap())) : "";
        String delivery = row("Delivery", o.getDelivery() > 0 ? EmailService.rupees(o.getDelivery()) : "no charge");

        String hero = heroUrl == null ? ""
                : "<div style=\"margin-bottom:24px;border-radius:8px;overflow:hidden;background:" + BG + ";\">"
                + "<img src=\"" + esc(heroUrl) + "\" alt=\"" + esc(o.getLines().get(0).getName())
                + "\" width=\"556\" style=\"display:block;width:100%;max-width:556px;height:auto;border:0;\"></div>";
        String inner =
                hero
                + "<div style=\"text-align:center;padding-top:8px;\">"
                + "<div style=\"display:inline-block;padding:6px 14px;border-radius:999px;background:" + BG + ";color:" + PRIMARY + ";" + CAPS + "\">Order received</div>"
                + "<h1 style=\"margin:16px 0 0;font-family:" + SERIF + ";font-size:30px;line-height:38px;font-weight:400;color:" + PRIMARY + ";\">Thank you for your order</h1>"
                + "</div>"
                + "<div style=\"margin-top:24px;padding:14px 20px;background:" + BG + ";border-radius:8px;text-align:center;color:" + GOLD + ";" + CAPS + "\">Order number: " + esc(o.getNumber()) + "</div>"
                + "<div style=\"margin-top:24px;padding:24px;background:" + PAPER + ";border-radius:8px;\">"
                + "<div style=\"color:" + GOLD + ";" + CAPS + "\">Order summary</div>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin-top:12px;border-top:1px solid " + LINE + ";\">" + items + "</table>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin-top:12px;border-top:1px solid " + LINE + ";padding-top:8px;\">"
                + row("Subtotal", EmailService.rupees(o.getSubtotal())) + discount + gift + delivery
                + "</table>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin-top:12px;border-top:1px solid " + LINE + ";\"><tr>"
                + "<td style=\"padding-top:14px;color:" + INK + ";" + CAPS + "\">Total</td>"
                + "<td align=\"right\" style=\"padding-top:14px;font-family:" + SERIF + ";font-size:22px;color:" + PRIMARY + ";\">" + EmailService.rupees(o.getTotal()) + "</td>"
                + "</tr></table>"
                + "</div>"
                + "<div style=\"margin-top:24px;padding:18px 20px;background:" + BG + ";border-radius:8px;font-size:14px;line-height:22px;color:" + MUTED + ";\">"
                + EmailService.paymentLine(o) + "</div>"
                + "<div style=\"margin-top:28px;text-align:center;font-size:14px;line-height:22px;color:" + MUTED + ";\">"
                + "You can follow your order with the order number and this email address on our tracking page.</div>"
                + button(siteUrl + "/track", "Track your order")
                + signoff(siteUrl);
        return layout(storeName, siteUrl, inner);
    }

    private static final String[][] PROGRESS = {
            {"processing", "Preparing"}, {"packed", "Packed"}, {"shipped", "Shipped"},
            {"in_transit", "In transit"}, {"delivered", "Delivered"}};

    /** Status update, in the same layout as the order email: progress steps, the order and a tracking link. */
    static String status(StoreOrder o, String statusLabel, String storeName, String siteUrl, String heroUrl) {
        String current = "dispatched".equals(o.getStatus()) ? "shipped" : o.getStatus();
        int reached = -1;
        for (int i = 0; i < PROGRESS.length; i++) {
            if (PROGRESS[i][0].equals(current)) reached = i;
        }
        StringBuilder steps = new StringBuilder();
        for (int i = 0; i < PROGRESS.length; i++) {
            boolean done = i <= reached;
            steps.append("<td align=\"center\" valign=\"top\" style=\"padding:0 2px;\">")
                    .append("<div style=\"width:14px;height:14px;margin:0 auto;border-radius:50%;background:")
                    .append(done ? PRIMARY : LINE).append(";\"></div>")
                    .append("<div style=\"margin-top:8px;font-size:11px;line-height:14px;color:")
                    .append(done ? INK : MUTED).append(";").append(CAPS).append("\">").append(PROGRESS[i][1]).append("</div></td>");
        }
        String progress = "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin-top:20px;\"><tr>"
                + steps + "</tr></table>";

        StringBuilder items = new StringBuilder();
        o.getLines().forEach(l -> items
                .append("<tr><td style=\"padding:8px 0;font-size:14px;color:").append(INK).append(";\">")
                .append(esc(l.getName())).append(" <span style=\"color:").append(MUTED).append(";\">× ").append(l.getQty()).append("</span>")
                .append("</td><td align=\"right\" style=\"padding:8px 0;font-size:14px;color:").append(INK)
                .append(";white-space:nowrap;\">").append(EmailService.rupees(l.getPrice() * l.getQty())).append("</td></tr>"));

        String hero = heroUrl == null ? ""
                : "<div style=\"margin-bottom:24px;border-radius:8px;overflow:hidden;background:" + BG + ";\">"
                + "<img src=\"" + esc(heroUrl) + "\" alt=\"" + esc(o.getLines().get(0).getName())
                + "\" width=\"556\" style=\"display:block;width:100%;max-width:556px;height:auto;border:0;\"></div>";
        String inner =
                hero
                + "<div style=\"text-align:center;padding-top:8px;\">"
                + "<div style=\"display:inline-block;padding:6px 14px;border-radius:999px;background:" + BG + ";color:" + PRIMARY + ";" + CAPS + "\">Order update</div>"
                + "<h1 style=\"margin:16px 0 0;font-family:" + SERIF + ";font-size:28px;line-height:36px;font-weight:400;color:" + PRIMARY + ";\">Your order is " + esc(statusLabel.toLowerCase()) + "</h1>"
                + "</div>"
                + "<div style=\"margin-top:24px;padding:14px 20px;background:" + BG + ";border-radius:8px;text-align:center;color:" + GOLD + ";" + CAPS + "\">Order number: " + esc(o.getNumber()) + "</div>"
                + (o.getTrackingNumber() == null || o.getTrackingNumber().isBlank() ? ""
                : "<div style=\"margin-top:12px;padding:14px 20px;background:" + PAPER + ";border-radius:8px;text-align:center;font-size:14px;line-height:22px;color:" + INK + ";\">"
                + "Shipped with " + esc(o.getCourier() == null || o.getCourier().isBlank() ? "India Post" : o.getCourier())
                + ". Tracking number: <strong>" + esc(o.getTrackingNumber()) + "</strong></div>")
                + (reached >= 0 ? progress : "")
                + "<div style=\"margin-top:24px;padding:24px;background:" + PAPER + ";border-radius:8px;\">"
                + "<div style=\"color:" + GOLD + ";" + CAPS + "\">Your pieces</div>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin-top:12px;border-top:1px solid " + LINE + ";\">" + items + "</table>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin-top:12px;border-top:1px solid " + LINE + ";\"><tr>"
                + "<td style=\"padding-top:12px;color:" + INK + ";" + CAPS + "\">Total</td>"
                + "<td align=\"right\" style=\"padding-top:12px;font-family:" + SERIF + ";font-size:20px;color:" + PRIMARY + ";\">" + EmailService.rupees(o.getTotal()) + "</td>"
                + "</tr></table>"
                + "</div>"
                + "<div style=\"margin-top:28px;text-align:center;font-size:14px;line-height:22px;color:" + MUTED + ";\">"
                + "You can follow your order any time with the order number and this email address on our tracking page.</div>"
                + button(siteUrl + "/track", "Track your order")
                + signoff(siteUrl);
        return layout(storeName, siteUrl, inner);
    }

    static String welcome(AppUser u, String storeName, String siteUrl) {
        String inner =
                "<div style=\"text-align:center;padding-top:8px;\">"
                + "<p style=\"margin:0;font-size:15px;color:" + MUTED + ";\">Hello " + esc(u.getName()) + ",</p>"
                + "<h1 style=\"margin:12px 0 0;font-family:" + SERIF + ";font-size:30px;font-weight:400;color:" + PRIMARY + ";\">Welcome to KADHA</h1>"
                + "<p style=\"margin:10px 0 0;color:" + GOLD + ";" + CAPS + "\">The Vasthra Edit • Tale of every thread</p>"
                + "</div>"
                + "<p style=\"margin:28px 0 0;text-align:center;font-size:16px;line-height:26px;color:" + INK + ";\">"
                + "Your account is ready. Your bag is saved between visits, and you can track orders from your account.</p>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin-top:28px;\"><tr>"
                + feature("Your saved bag", "Your bag stays saved when you come back.")
                + feature("Track your order", "See where your order is anytime.")
                + "</tr></table>"
                + button(siteUrl + "/collections", "Explore collections")
                + "<div style=\"margin-top:12px;text-align:center;\"><a href=\"" + siteUrl + "/account\" style=\"font-size:13px;color:" + PRIMARY + ";\">Visit your account →</a></div>"
                + signoff(siteUrl);
        return layout(storeName, siteUrl, inner);
    }

    private static String row(String label, String value) {
        return "<tr><td style=\"padding:6px 0;font-size:14px;color:" + MUTED + ";\">" + label + "</td>"
                + "<td align=\"right\" style=\"padding:6px 0;font-size:14px;color:" + MUTED + ";white-space:nowrap;\">" + value + "</td></tr>";
    }

    private static String feature(String title, String text) {
        return "<td width=\"50%\" valign=\"top\" style=\"padding:0 6px;\">"
                + "<div style=\"background:" + PAPER + ";border-radius:8px;padding:20px;\">"
                + "<div style=\"font-family:" + SERIF + ";font-size:18px;font-weight:600;color:" + INK + ";\">" + title + "</div>"
                + "<div style=\"margin-top:6px;font-size:13px;line-height:20px;color:" + MUTED + ";\">" + text + "</div>"
                + "</div></td>";
    }

    private static String button(String href, String label) {
        return "<div style=\"margin-top:28px;text-align:center;\"><a href=\"" + href + "\" style=\"display:inline-block;background:" + PRIMARY
                + ";color:#ffffff;" + CAPS + "padding:14px 32px;border-radius:8px;text-decoration:none;\">" + label + "</a></div>";
    }

    private static String signoff(String siteUrl) {
        return "<div style=\"margin-top:32px;text-align:center;\">"
                + "<img src=\"" + siteUrl + "/assets/email/lotus.png\" alt=\"\" width=\"28\" height=\"28\" "
                + "style=\"display:block;margin:0 auto;width:28px;height:28px;border:0;\">"
                + "<div style=\"font-family:" + SERIF + ";font-style:italic;font-size:20px;color:" + PRIMARY + ";\">With warmth,</div>"
                + "<div style=\"margin-top:6px;color:" + GOLD + ";" + CAPS + "\">KADHA</div>"
                + "</div>";
    }

    private static String layout(String storeName, String siteUrl, String inner) {
        return "<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<link href=\"https://fonts.googleapis.com/css2?family=Playfair+Display:ital,wght@0,400;0,500;0,600;1,400&amp;family=Plus+Jakarta+Sans:wght@400;500;600&amp;display=swap\" rel=\"stylesheet\">"
                + "</head><body style=\"margin:0;padding:0;background:" + BG + ";font-family:" + SANS + ";color:" + INK + ";\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:" + BG + ";padding:32px 12px;\"><tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:620px;background:#ffffff;border:1px solid " + LINE + ";border-radius:8px;\">"
                + "<tr><td align=\"center\" style=\"padding:40px 24px 16px;\">"
                + "<div style=\"font-family:" + SERIF + ";font-size:28px;font-weight:500;color:" + PRIMARY + ";\">" + esc(storeName) + ": The Vasthra Edit</div>"
                + "<div style=\"margin:24px auto 0;width:96px;height:1px;background:rgba(119,90,25,0.4);\"></div>"
                + "</td></tr>"
                + "<tr><td style=\"padding:8px 32px 32px;\">" + inner + "</td></tr>"
                + "<tr><td align=\"center\" style=\"padding:24px;background:" + PAPER + ";border-top:1px solid rgba(216,193,195,0.6);font-size:12px;color:" + MUTED + ";\">"
                + "<div style=\"font-weight:500;color:" + INK + ";\">" + esc(storeName) + " • The Vasthra Edit — Tale of every thread</div>"
                + "<div style=\"margin-top:6px;\">Customer Care: <a href=\"mailto:kadhathevasthraedit@gmail.com\" style=\"color:" + PRIMARY + ";\">kadhathevasthraedit@gmail.com</a></div>"
                + "<div style=\"margin-top:10px;\"><a href=\"" + siteUrl + "\" style=\"color:" + MUTED + ";\">Visit our store</a></div>"
                + "</td></tr>"
                + "</table></td></tr></table></body></html>";
    }
}
