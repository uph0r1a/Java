package com.coffeeshop.coffeeshopmanagement.service;

import com.coffeeshop.coffeeshopmanagement.dao.CategoryDAO;
import com.coffeeshop.coffeeshopmanagement.dao.OrderDAO;
import com.coffeeshop.coffeeshopmanagement.dao.ProductDAO;
import com.coffeeshop.coffeeshopmanagement.dao.TestDatabaseSupport;
import com.coffeeshop.coffeeshopmanagement.model.Category;
import com.coffeeshop.coffeeshopmanagement.model.Order;
import com.coffeeshop.coffeeshopmanagement.model.OrderItem;
import com.coffeeshop.coffeeshopmanagement.model.PaymentMethod;
import com.coffeeshop.coffeeshopmanagement.model.Product;
import com.coffeeshop.coffeeshopmanagement.model.Role;
import com.coffeeshop.coffeeshopmanagement.util.TestSession;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * TODO 6.78 (mutation sweep, profile pit-db): the two calls of {@link OrderService} that only pass through to the database layer
 * and had no test of their own: "the same as last time" for a customer, and the autosave of the sales screen.
 */
public class OrderServiceEdgesTest {

    private final OrderService orders = new OrderService();
    private Product product;

    @BeforeClass
    public static void setUpDatabase() {
        TestSession.admin();
        TestDatabaseSupport.ensureReady();
    }

    @AfterClass
    public static void signOut() {
        TestSession.clear();
    }

    @Before
    public void createProduct() {
        TestSession.admin();
        Category category = new Category();
        category.setName("test-order-edges-category-" + UUID.randomUUID());
        category.setActive(true);
        new CategoryDAO().insert(category);
        product = new Product();
        product.setName("test-order-edges-product-" + UUID.randomUUID());
        product.setCategoryId(category.getId());
        product.setPrice(new BigDecimal("40000"));
        product.setStock(1000);
        product.setActive(true);
        new ProductDAO().insert(product);
    }

    private OrderItem line(int quantity) {
        OrderItem item = new OrderItem();
        item.setProductId(product.getId());
        item.setProductName(product.getName());
        item.setQuantity(quantity);
        item.setUnitPrice(product.getPrice());
        item.setLineTotal(product.getPrice().multiply(BigDecimal.valueOf(quantity)));
        return item;
    }

    @Test
    public void theLastPaidOrderOfACustomerIsFoundForTheSameAsLastTime() {
        String phone = "09" + String.format(Locale.ROOT, "%08d", new Random().nextInt(100_000_000));
        BigDecimal total = new BigDecimal("80000");
        CheckoutService.Payment cash = new CheckoutService.Payment(PaymentMethod.CASH, BigDecimal.ZERO, null, total, null, null);
        CheckoutService.PaidOrder paid = new CheckoutService().pay(null, List.of(line(2)), total, null,
                "Test Customer " + UUID.randomUUID().toString().substring(0, 6), phone, null, cash, null, Role.ADMIN);
        assertNotNull("the sale made a customer", paid.customer());

        Optional<OrderDAO.LastOrder> last = orders.lastOrderOf(paid.customer().getId());

        assertTrue(last.isPresent());
        assertEquals(paid.order().getId(), last.get().orderId());
        assertEquals(1, last.get().items().size());
        assertEquals(2, last.get().items().get(0).getQuantity());
    }

    @Test
    public void aCustomerWithNoPaidOrderHasNothingToRepeat() {
        assertTrue(orders.lastOrderOf(-5).isEmpty());
    }

    @Test
    public void theAutosaveWritesTheLinesOfAnOpenOrderAndSaysSo() {
        Order open = orders.start(null, "", "", null).order();
        try {
            OrderDAO.SaveResult result = orders.autosave(open, List.of(line(3)));

            assertNotNull(result);
            assertTrue(result.stillOpen());
            assertTrue(result.saved());
            List<OrderItem> saved = new OrderDAO().findItemsByOrderId(open.getId());
            assertEquals(1, saved.size());
            assertEquals(3, saved.get(0).getQuantity());
        } finally {
            new OrderDAO().cancelOpenTakeAway(open.getId());
        }
    }
}
