package com.tklens.service;

import com.tklens.domain.Order;
import com.tklens.domain.OrderItem;
import com.tklens.domain.OrderStatus;
import com.tklens.domain.Product;
import com.tklens.dto.CheckoutRequest;
import com.tklens.dto.OrderResponse;
import com.tklens.repository.OrderRepository;
import java.math.BigDecimal;
import java.security.SecureRandom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderService {

    private static final String ORDER_NUMBER_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrderRepository orderRepository;
    private final ProductService productService;

    public OrderService(OrderRepository orderRepository, ProductService productService) {
        this.orderRepository = orderRepository;
        this.productService = productService;
    }

    @Transactional
    public OrderResponse checkout(CheckoutRequest request) {
        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setCustomerName(request.customerName());
        order.setEmail(request.email());
        order.setPhone(request.phone());
        order.setAddress(request.address());
        order.setStatus(OrderStatus.CONFIRMED);

        BigDecimal total = BigDecimal.ZERO;
        for (CheckoutRequest.Item item : request.items()) {
            Product product = productService.getEntity(item.productId());
            BigDecimal lineTotal = product.getPricePerUnit()
                    .multiply(BigDecimal.valueOf(item.quantity()));
            order.addItem(new OrderItem(product.getId(), product.getName(), product.getUnit(),
                    product.getPricePerUnit(), item.quantity(), lineTotal));
            total = total.add(lineTotal);
        }
        order.setTotalAmount(total);

        Order saved = orderRepository.save(order);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public OrderResponse getInvoice(Long orderId) {
        return orderRepository.findById(orderId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Order not found: " + orderId));
    }

    @Transactional(readOnly = true)
    public OrderResponse getInvoiceByNumber(String orderNumber) {
        return orderRepository.findByOrderNumber(orderNumber)
                .map(this::toResponse)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Order not found: " + orderNumber));
    }

    private OrderResponse toResponse(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getCustomerName(),
                order.getEmail(),
                order.getPhone(),
                order.getAddress(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getCreatedAt(),
                order.getItems().stream()
                        .map(i -> new OrderResponse.Item(i.getProductId(), i.getProductName(),
                                i.getUnit(), i.getUnitPrice(), i.getQuantity(), i.getLineTotal()))
                        .toList());
    }

    private String generateOrderNumber() {
        StringBuilder sb = new StringBuilder("TK-");
        for (int i = 0; i < 8; i++) {
            sb.append(ORDER_NUMBER_ALPHABET.charAt(RANDOM.nextInt(ORDER_NUMBER_ALPHABET.length())));
        }
        return sb.toString();
    }
}