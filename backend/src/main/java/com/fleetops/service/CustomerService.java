package com.fleetops.service;

import com.fleetops.dto.CreateCustomerRequest;
import com.fleetops.dto.UpdateCustomerRequest;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.Customer;
import com.fleetops.model.CustomerType;
import com.fleetops.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class CustomerService {

    private final CustomerRepository repository;

    public List<Customer> getAll() {
        return repository.findAll();
    }

    public Customer getById(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + id));
    }

    public Customer create(CreateCustomerRequest request) {
        Customer customer = Customer.builder()
                .id("CU-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .name(request.getName())
                .email(request.getEmail())
                .phone(request.getPhone())
                .address(request.getAddress())
                .city(request.getCity())
                .state(request.getState())
                .pincode(request.getPincode())
                .type(request.getType() != null ? request.getType() : CustomerType.INDIVIDUAL)
                .registeredAt(LocalDateTime.now())
                .active(true)
                .build();
        return repository.save(customer);
    }

    public Customer update(String id, UpdateCustomerRequest request) {
        Customer customer = getById(id);

        if (request.getName() != null) customer.setName(request.getName());
        if (request.getEmail() != null) customer.setEmail(request.getEmail());
        if (request.getPhone() != null) customer.setPhone(request.getPhone());
        if (request.getAddress() != null) customer.setAddress(request.getAddress());
        if (request.getCity() != null) customer.setCity(request.getCity());
        if (request.getState() != null) customer.setState(request.getState());
        if (request.getPincode() != null) customer.setPincode(request.getPincode());
        if (request.getType() != null) customer.setType(request.getType());
        if (request.getActive() != null) customer.setActive(request.getActive());

        return repository.save(customer);
    }

    public void delete(String id) {
        if (!repository.existsById(id)) throw new ResourceNotFoundException("Customer not found with ID: " + id);
        repository.deleteById(id);
    }
}
