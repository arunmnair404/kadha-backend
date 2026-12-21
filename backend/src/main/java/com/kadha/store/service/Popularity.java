package com.kadha.store.service;

import com.kadha.store.domain.Product;
import com.kadha.store.domain.ProductEvent;
import com.kadha.store.repo.OrderRepository;
import com.kadha.store.repo.ProductEventRepository;
import com.kadha.store.repo.ProductRepository;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * "Most loved" ranking. Score = orders x 5 + wishlist adds x 2 + page views / 50,
 * counting only the last 30 days. Recalculated every night (Indian time).
 */
@Service
public class Popularity {

    public static final int MOST_LOVED_COUNT = 6;
    private static final int WINDOW_DAYS = 30;
    private static final String VIEW = "view";
    private static final String WISH = "wish";

    private final ProductRepository products;
    private final ProductEventRepository events;
    private final OrderRepository orders;

    public Popularity(ProductRepository products, ProductEventRepository events, OrderRepository orders) {
        this.products = products;
        this.events = events;
        this.orders = orders;
    }

    /** The score formula. Kept separate so it can be tested without a database. */
    public static double score(long orderCount, long wishCount, long viewCount) {
        return orderCount * 5.0 + wishCount * 2.0 + viewCount / 50.0;
    }

    /** Ids of the highest-scoring pieces (score above zero), at most {@code count}. */
    public static Set<String> topIds(List<Product> list, int count) {
        return list.stream()
                .filter(p -> p.getPopularityScore() > 0)
                .sorted(Comparator.comparingDouble(Product::getPopularityScore).reversed().thenComparing(Product::getId))
                .limit(count)
                .map(Product::getId)
                .collect(Collectors.toSet());
    }

    /** Records a page view or a wishlist add for a product. */
    @Transactional
    public void record(String productId, String type) {
        if (!VIEW.equals(type) && !WISH.equals(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown event.");
        }
        if (!products.existsById(productId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Not found");
        }
        events.save(new ProductEvent(productId, type, Instant.now()));
    }

    /** Nightly: recalculates every product's score and stamps pieces that are sold out. */
    @Scheduled(cron = "0 0 3 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void recalculate() {
        Instant since = Instant.now().minus(Duration.ofDays(WINDOW_DAYS));
        Instant now = Instant.now();
        for (Product p : products.findAll()) {
            if (p.getStock() <= 0 && p.getSoldOutAt() == null) p.setSoldOutAt(now);
            long orderCount = orders.countOrdersWithProductSince(p.getId(), since);
            long wishCount = events.countByProductIdAndTypeAndCreatedAtAfter(p.getId(), WISH, since);
            long viewCount = events.countByProductIdAndTypeAndCreatedAtAfter(p.getId(), VIEW, since);
            p.setPopularityScore(score(orderCount, wishCount, viewCount));
            products.save(p);
        }
    }
}
