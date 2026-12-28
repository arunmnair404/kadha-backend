package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @Column(length = 40)
    private String id;

    @Column(length = 160, nullable = false)
    private String name;

    @Column(length = 20)
    private String category;

    private int price;
    private int stock;

    @Column(length = 80)
    private String fabric;

    // Shown on the product page under Details. Empty values are hidden.
    @Column(length = 120)
    private String weave;
    @Column(length = 120)
    private String weight;
    @Column(length = 120)
    private String pallu;
    @Column(length = 120)
    private String blouse;

    // Tags used by the collections filters. Empty values are not offered as filters.
    @Column(length = 120)
    private String cluster;
    @Column(length = 60)
    private String colour;
    @Column(length = 60)
    private String occasion;
    @Column(length = 60)
    private String loomBatch;

    @Column(length = 2000)
    private String description;

    @Column(length = 500)
    private String image;

    @Column(length = 500)
    private String video;

    @ElementCollection
    @CollectionTable(name = "product_photos", joinColumns = @JoinColumn(name = "product_id"))
    @Column(name = "url", length = 500)
    private List<String> photos = new ArrayList<>();

    // Shown in the "Featured" homepage row when set in the admin.
    // Wrapper types so existing rows migrate cleanly (a NOT NULL column cannot be added to a filled table).
    private Boolean featured;

    // Hand-picked Bestseller tag, set in the admin. Not calculated automatically.
    private Boolean bestseller;

    // Shown on the product page only when the admin has entered it.
    @Column(length = 80)
    private String sareeLength;

    // Pre-orders for a sold-out piece that can be re-sourced. Lead days default to 12 when empty.
    private Boolean preorderEnabled;
    private Integer preorderLeadDays;

    // Position in "The Edit" on the homepage (lowest first). Empty means not ordered.
    private Integer featuredOrder;

    // When the last piece sold. Sold pieces stay visible for 7 days, then drop out of the catalogue.
    private Instant soldOutAt;

    // Recalculated nightly from the last 30 days (see Popularity).
    private Double popularityScore;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    private List<Review> reviews = new ArrayList<>();

    // When the piece was added. Null for pieces added before this field existed.
    private Instant createdAt;

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public int getPrice() { return price; }
    public void setPrice(int price) { this.price = price; }
    public int getStock() { return stock; }
    public void setStock(int stock) { this.stock = stock; }
    public String getFabric() { return fabric; }
    public void setFabric(String fabric) { this.fabric = fabric; }
    public String getWeave() { return weave; }
    public void setWeave(String weave) { this.weave = weave; }
    public String getWeight() { return weight; }
    public void setWeight(String weight) { this.weight = weight; }
    public String getPallu() { return pallu; }
    public void setPallu(String pallu) { this.pallu = pallu; }
    public String getBlouse() { return blouse; }
    public void setBlouse(String blouse) { this.blouse = blouse; }
    public String getCluster() { return cluster; }
    public void setCluster(String cluster) { this.cluster = cluster; }
    public String getColour() { return colour; }
    public void setColour(String colour) { this.colour = colour; }
    public String getOccasion() { return occasion; }
    public void setOccasion(String occasion) { this.occasion = occasion; }
    public String getLoomBatch() { return loomBatch; }
    public void setLoomBatch(String loomBatch) { this.loomBatch = loomBatch; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getImage() { return image; }
    public void setImage(String image) { this.image = image; }
    public String getVideo() { return video; }
    public void setVideo(String video) { this.video = video; }
    public List<String> getPhotos() { return photos; }
    public void setPhotos(List<String> photos) { this.photos = photos; }
    public List<Review> getReviews() { return reviews; }
    public void setReviews(List<Review> reviews) { this.reviews = reviews; }

    public String getSareeLength() { return sareeLength; }
    public void setSareeLength(String v) { this.sareeLength = v; }

    public boolean isPreorderEnabled() { return Boolean.TRUE.equals(preorderEnabled); }
    public void setPreorderEnabled(boolean v) { this.preorderEnabled = v; }
    public int getPreorderLeadDays() { return preorderLeadDays == null ? 12 : preorderLeadDays; }
    public void setPreorderLeadDays(Integer v) { this.preorderLeadDays = v; }

    public boolean isBestseller() { return Boolean.TRUE.equals(bestseller); }
    public void setBestseller(boolean bestseller) { this.bestseller = bestseller; }

    public boolean isFeatured() { return Boolean.TRUE.equals(featured); }
    public void setFeatured(boolean featured) { this.featured = featured; }

    public Instant getSoldOutAt() { return soldOutAt; }
    public void setSoldOutAt(Instant soldOutAt) { this.soldOutAt = soldOutAt; }

    public double getPopularityScore() { return popularityScore == null ? 0 : popularityScore; }
    public void setPopularityScore(double popularityScore) { this.popularityScore = popularityScore; }

    public Integer getFeaturedOrder() { return featuredOrder; }
    public void setFeaturedOrder(Integer featuredOrder) { this.featuredOrder = featuredOrder; }
}
