package com.thoeun.agriculture.services.sales;

import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Inventory;
import com.thoeun.agriculture.models.Livestock;
import com.thoeun.agriculture.models.Sales;
import com.thoeun.agriculture.repository.InventoryRepository;
import com.thoeun.agriculture.repository.LivestockRepository;
import com.thoeun.agriculture.repository.SalesRepository;
import com.thoeun.agriculture.services.FarmService.IFarmService;
import com.thoeun.agriculture.stock.StockMovement;
import com.thoeun.agriculture.stock.StockService;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@AllArgsConstructor
public class SaleServices implements ISaleServices{

    private final SalesRepository salesRepository;
    private final IFarmService farmService;
    private final InventoryRepository inventoryRepository;
    private final StockService stockService;

    @Override
    @Transactional
    public Sales createSales(Sales sales) {
        // Ignore any client-supplied ID so create can't overwrite an existing row
        sales.setSaleId(null);
        Farm farm = farmService.getFarmById(sales.getFarm().getFarmId());
        if (farm == null) {
            throw  new ResourceNotFoundException("Farm Not Found!");
        }
        sales.setFarm(farm);
        sales.setInventory(resolveInventory(sales.getInventoryId()));
        Sales saved = salesRepository.save(sales);
        takeFromStock(saved, 1);
        return saved;
    }

    @Override
    public Sales getSaleById(Long saleId) {
        return salesRepository.findById(saleId)
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found with ID: " + saleId));
    }

    @Override
    public List<Sales> getAllSales() {
        try {
            return salesRepository.findAll();
        } catch (ResourceNotFoundException e) {
            throw new ResourceNotFoundException("Error : ");
        }
    }

    @Override
    @Transactional
    public Sales updateSale(Long saleId, Sales sales) {
        Sales updateSales = salesRepository.findById(saleId).orElseThrow(() -> new ResourceNotFoundException("Sale not found!"));
        // Put the old quantity back, then take the new one
        takeFromStock(updateSales, -1);
        updateSales.setInventory(resolveInventory(sales.getInventoryId()));
        updateSales.setProductName(sales.getProductName());
        updateSales.setQuantitySold(sales.getQuantitySold());
        updateSales.setSaleDate(sales.getSaleDate());
        updateSales.setRevenue(sales.getRevenue());
        updateSales.setBuyerName(sales.getBuyerName());
        // Moving to another farm: load it so a missing ID is a 404, not a broken reference
        if (sales.getFarmId() != null && !sales.getFarmId().equals(updateSales.getFarmId())) {
            updateSales.setFarm(farmService.getFarmById(sales.getFarmId()));
        }
        Sales saved = salesRepository.save(updateSales);
        takeFromStock(saved, 1);
        return saved;
    }

    @Override
    @Transactional
    public void deleteSale(Long saleId) {
        Sales sale = salesRepository.findById(saleId).orElseThrow(() -> new ResourceNotFoundException("Sale Not Found!"));
        takeFromStock(sale, -1);
        salesRepository.delete(sale);
    }

    // Loaded through the tenant filter, so another organization's item is a 404
    private Inventory resolveInventory(Long inventoryId) {
        if (inventoryId == null) {
            return null;
        }
        return inventoryRepository.findById(inventoryId).orElseThrow(() -> new ResourceNotFoundException("Inventory item not found"));
    }

    /** sign 1 takes the sold quantity out of stock, -1 puts it back. */
    private void takeFromStock(Sales sale, int sign) {
        if (sale.getInventory() == null || sale.getQuantitySold() == null) {
            return;
        }
        BigDecimal delta = sign > 0 ? sale.getQuantitySold().negate() : sale.getQuantitySold();
        stockService.record(sale.getInventory(), delta, StockMovement.Source.SALE, sale.getSaleId(), sale.getSaleDate(),
                (sign > 0 ? "Sold to " : "Sale changed: ") + sale.getBuyerName());
    }
}
