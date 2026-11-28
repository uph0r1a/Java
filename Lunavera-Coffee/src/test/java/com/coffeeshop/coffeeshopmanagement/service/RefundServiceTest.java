package com.coffeeshop.coffeeshopmanagement.service;

import com.coffeeshop.coffeeshopmanagement.dao.CategoryDAO;
import com.coffeeshop.coffeeshopmanagement.dao.IngredientDAO;
import com.coffeeshop.coffeeshopmanagement.dao.OrderDAO;
import com.coffeeshop.coffeeshopmanagement.dao.ProductDAO;
import com.coffeeshop.coffeeshopmanagement.dao.RefundDAO;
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
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * TODO 6.78 (mutation sweep, profile pit-db): {@link RefundService} on the shared test database: the refundable lines of a paid
 * order, a refund, the refunds listed afterwards, and the reason the box suggests for something made to order.
 */
public class RefundServiceTest {

    private final RefundService refunds = new RefundService();
    private final OrderDAO orderDAO = new OrderDAO();
    private Category category;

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
    public void createCategory() {
        TestSession.admin();
        category = new Category();
        category.setName("test-refund-service-category-" + UUID.randomUUID());
        category.setActive(true);
        new CategoryDAO().insert(category);
    }

    private Product newProduct(int stock) {
        Product product = new Product();
        product.setName("test-refund-service-product-" + UUID.randomUUID());
        product.setCategoryId(category.getId());
        product.setPrice(new BigDecimal("50000"));
        product.setStock(stock);
        product.setActive(true);
        return new ProductDAO().insert(product);
    }

    private static OrderItem lineFor(Product product, int quantity) {
        OrderItem item = new OrderItem();
        item.setProductId(product.getId());
        item.setProductName(product.getName());
        item.setQuantity(quantity);
        item.setUnitPrice(product.getPrice());
        item.setLineTotal(product.getPrice().multiply(BigDecimal.valueOf(quantity)));
        return item;
    }

    private Order paid(Product product, int quantity) {
        BigDecimal total = product.getPrice().multiply(BigDecimal.valueOf(quantity));
        CheckoutService.Payment cash = new CheckoutService.Payment(PaymentMethod.CASH, BigDecimal.ZERO, null, total, null, null);
        return new CheckoutService().pay(null, List.of(lineFor(product, quantity)), total, null, "", "", null, cash, null, Role.ADMIN).order();
    }

    @Test
    public void loadShowsThePaidOrderAndItsRefundableLines() {
        Order order = paid(newProduct(10), 2);

        RefundDAO.State state = refunds.load(order.getId());

        assertEquals(order.getId(), state.orderId());
        assertEquals(0, new BigDecimal("100000").compareTo(state.total()));
        assertEquals(1, state.lines().size());
        assertEquals(2, state.lines().get(0).quantity());
        assertEquals(2, state.lines().get(0).remaining());
    }

    @Test
    public void aRefundIsMadeAndThenListedForTheOrder() {
        Order order = paid(newProduct(10), 2);
        int lineId = orderDAO.findItemsByOrderId(order.getId()).get(0).getId();
        assertTrue("nothing refunded yet", refunds.forOrder(order.getId()).isEmpty());

        RefundDAO.Result result = refunds.refund(order.getId(), Map.of(lineId, 1), true, PaymentMethod.CASH, "one was wrong");

        assertNotNull(result);
        assertEquals(0, new BigDecimal("50000").compareTo(result.amount()));
        assertEquals(1, result.lines());
        List<RefundDAO.RefundRow> rows = refunds.forOrder(order.getId());
        assertEquals(1, rows.size());
        assertEquals(lineId, rows.get(0).itemId());
        assertEquals(1, rows.get(0).quantity());
        assertEquals("one was wrong", rows.get(0).reason());
        assertEquals("one piece is left to refund", 1, refunds.load(order.getId()).lines().get(0).remaining());
    }

    @Test
    public void somethingMadeToOrderSuggestsTheMadeReasonAndAnythingElseSuggestsNone() {
        Product plain = newProduct(10);
        assertNull(refunds.suggestedReasonKey(paid(plain, 1).getId()));

        Product made = newProduct(0);
        var beans = new IngredientDAO().insert("test-refund-beans-" + UUID.randomUUID(), "g", 500, 50);
        new IngredientDAO().saveRecipe(made.getId(), List.of(new long[]{beans.id(), 18}));
        assertEquals(RefundDefaults.MADE_REASON_KEY, refunds.suggestedReasonKey(paid(made, 1).getId()));
    }
}
