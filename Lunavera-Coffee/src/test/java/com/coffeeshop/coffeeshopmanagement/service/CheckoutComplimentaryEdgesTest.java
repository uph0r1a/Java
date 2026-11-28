package com.coffeeshop.coffeeshopmanagement.service;

import com.coffeeshop.coffeeshopmanagement.dao.CategoryDAO;
import com.coffeeshop.coffeeshopmanagement.dao.DataAccessException;
import com.coffeeshop.coffeeshopmanagement.dao.OrderDAO;
import com.coffeeshop.coffeeshopmanagement.dao.ProductDAO;
import com.coffeeshop.coffeeshopmanagement.dao.TableDAO;
import com.coffeeshop.coffeeshopmanagement.dao.TestDatabaseSupport;
import com.coffeeshop.coffeeshopmanagement.model.Category;
import com.coffeeshop.coffeeshopmanagement.model.Order;
import com.coffeeshop.coffeeshopmanagement.model.OrderItem;
import com.coffeeshop.coffeeshopmanagement.model.OrderStatus;
import com.coffeeshop.coffeeshopmanagement.model.PaymentMethod;
import com.coffeeshop.coffeeshopmanagement.model.Product;
import com.coffeeshop.coffeeshopmanagement.model.Role;
import com.coffeeshop.coffeeshopmanagement.service.ComplimentaryRules.Give;
import com.coffeeshop.coffeeshopmanagement.service.ComplimentaryRules.Kind;
import com.coffeeshop.coffeeshopmanagement.util.AppClock;
import com.coffeeshop.coffeeshopmanagement.util.I18n;
import com.coffeeshop.coffeeshopmanagement.util.TestSession;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.Assert.*;

/**
 * TODO 6.78 (mutation sweep, profile pit-db): the parts of {@link CheckoutService#pay} for a free bill (rule D26) that
 * {@code ComplimentaryDatabaseTest} does not reach: a voucher code on a free bill, a free bill of an order that was saved
 * as open, an order object with no saved id, and the table that is freed. The clock is pinned to a day of its own.
 */
public class CheckoutComplimentaryEdgesTest {

    private final CheckoutService checkout = new CheckoutService();
    private final OrderService orders = new OrderService();
    private LocalDate savedToday;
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
    public void setUp() {
        TestSession.admin();
        savedToday = AppClock.today();
        AppClock.fix(LocalDate.of(2400, 1, 1).plusDays(new Random().nextInt(30_000)).atTime(12, 0));
        Category category = new Category();
        category.setName("test-free-edges-category-" + UUID.randomUUID());
        category.setActive(true);
        new CategoryDAO().insert(category);
        product = new Product();
        product.setName("test-free-edges-product-" + UUID.randomUUID());
        product.setCategoryId(category.getId());
        product.setPrice(new BigDecimal("40000"));
        product.setCost(new BigDecimal("12000"));
        product.setStock(100000);
        product.setActive(true);
        new ProductDAO().insert(product);
    }

    @After
    public void restoreClock() {
        AppClock.pinDate(savedToday);
    }

    private OrderItem line(int quantity) {
        OrderItem item = new OrderItem();
        item.setProductId(product.getId());
        item.setProductName(product.getName());
        item.setQuantity(quantity);
        item.setUnitPrice(new BigDecimal("40000"));
        item.setLineTotal(new BigDecimal("40000").multiply(BigDecimal.valueOf(quantity)));
        return item;
    }

    private static CheckoutService.Payment freeWithVoucherCode(String code) {
        return new CheckoutService.Payment(PaymentMethod.COMPLIMENTARY, BigDecimal.ZERO, null, BigDecimal.ZERO, null, null, 0, null, code,
                null, null, false, new Give(Kind.OWNER, null, null));
    }

    private Order payFree(Integer table, Order open, CheckoutService.Payment payment) {
        return checkout.pay(table, List.of(line(1)), new BigDecimal("40000"), null, "", "", open, payment, null, Role.ADMIN).order();
    }

    private static boolean occupied(int table) {
        return new TableDAO().findAll().stream().anyMatch(t -> t.getTableNumber() == table && t.isOccupied());
    }

    // ---- a voucher code does not belong on a free bill ----

    @Test
    public void aVoucherCodeOnAFreeBillIsRefused() {
        try {
            payFree(null, null, freeWithVoucherCode("SOMECODE"));
            fail("a voucher on a free bill");
        } catch (DataAccessException expected) {
            assertEquals(I18n.t("complimentary.problem.only"), expected.getMessage());
        }
    }

    @Test
    public void aBlankVoucherCodeIsNoVoucherAndTheFreeBillIsMade() {
        Order paid = payFree(null, null, freeWithVoucherCode("   "));
        assertEquals(OrderStatus.PAID, paid.getStatus());
    }

    // ---- an order that was saved as open ----

    @Test
    public void aFreeBillOfASavedOpenOrderPaysThatOrderAndFreesItsTable() {
        TableDAO tables = new TableDAO();
        tables.setEmpty(10);
        Order open = orders.start(10, "", "", null).order();
        assertTrue("the open order holds the table", occupied(10));

        Order paid = payFree(10, open, CheckoutService.Payment.free(new Give(Kind.OWNER, null, null)));

        assertEquals("the same order, not a new one", open.getId(), paid.getId());
        Order read = new OrderDAO().findById(open.getId()).orElseThrow();
        assertEquals(OrderStatus.PAID, read.getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(read.getTotal()));
        assertFalse("paying freed the table", occupied(10));
    }

    @Test
    public void anOrderObjectWithoutASavedIdIsMadeAsANewFreeOrder() {
        Order notSaved = new Order();
        assertEquals(0, notSaved.getId());

        Order paid = payFree(null, notSaved, CheckoutService.Payment.free(new Give(Kind.OWNER, null, null)));

        assertTrue("a new row was made", paid.getId() > 0);
        assertEquals(OrderStatus.PAID, new OrderDAO().findById(paid.getId()).orElseThrow().getStatus());
    }

    // ---- a new free order at a table ----

    @Test
    public void aNewFreeBillAtATableFreesTheTable() {
        TableDAO tables = new TableDAO();
        tables.setOccupied(8, null);
        assertTrue(occupied(8));

        payFree(8, null, CheckoutService.Payment.free(new Give(Kind.OWNER, null, null)));

        assertFalse(occupied(8));
    }
}
