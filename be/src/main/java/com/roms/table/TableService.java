package com.roms.table;

import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class TableService {

    private final TableRepository tableRepository;

    public TableService(TableRepository tableRepository) {
        this.tableRepository = tableRepository;
    }

    @Transactional(readOnly = true)
    public List<RestaurantTable> getTables() {
        return tableRepository.findAllByActiveTrueOrderByNameAsc();
    }

    public RestaurantTable create(String name, int capacity) {
        String trimmedName = name.trim();
        if (tableRepository.existsByNameAndActiveTrue(trimmedName)) {
            throw duplicateName();
        }
        return saveTable(new RestaurantTable(trimmedName, capacity));
    }

    public RestaurantTable update(UUID id, String name, int capacity) {
        RestaurantTable table = findActiveTable(id);
        String trimmedName = name.trim();
        if (tableRepository.existsByNameAndActiveTrueAndIdNot(trimmedName, id)) {
            throw duplicateName();
        }
        table.update(trimmedName, capacity);
        return saveTable(table);
    }

    private RestaurantTable saveTable(RestaurantTable table) {
        try {
            // Flush here so concurrent name conflicts are translated before commit.
            return tableRepository.saveAndFlush(table);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getMostSpecificCause().getMessage() != null
                    && exception.getMostSpecificCause().getMessage().toLowerCase(java.util.Locale.ROOT)
                            .contains("uq_restaurant_tables_active_name")) {
                throw duplicateName();
            }
            throw exception;
        }
    }

    private ResponseStatusException duplicateName() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Tên bàn đã được sử dụng");
    }

    public void deactivate(UUID id) {
        RestaurantTable table = findActiveTable(id);
        if (table.getStatus() != TableStatus.AVAILABLE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể tắt bàn đang có khách");
        }
        table.deactivate();
    }

    private RestaurantTable findActiveTable(UUID id) {
        return tableRepository.findById(id)
                .filter(RestaurantTable::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy bàn"));
    }
}
