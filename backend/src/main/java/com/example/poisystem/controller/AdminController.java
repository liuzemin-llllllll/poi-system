package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.dto.BankAdminRequest;
import com.example.poisystem.dto.CommunityAdminRequest;
import com.example.poisystem.entity.Bank;
import com.example.poisystem.entity.Community;
import com.example.poisystem.service.DataAdminService;
import com.example.poisystem.service.AiAssistantService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final DataAdminService dataAdminService;
    private final AiAssistantService aiAssistantService;

    public AdminController(DataAdminService dataAdminService,
                           AiAssistantService aiAssistantService) {
        this.dataAdminService = dataAdminService;
        this.aiAssistantService = aiAssistantService;
    }

    @PutMapping("/banks/{id}")
    public ApiResponse<Bank> updateBank(@PathVariable Long id,
                                        @Valid @RequestBody BankAdminRequest request) {
        return ApiResponse.ok("银行信息已更新", dataAdminService.updateBank(id, request));
    }

    @PutMapping("/communities/{id}")
    public ApiResponse<Community> updateCommunity(@PathVariable Long id,
                                                  @Valid @RequestBody CommunityAdminRequest request) {
        return ApiResponse.ok("小区信息已更新", dataAdminService.updateCommunity(id, request));
    }

    @PostMapping("/communities/import")
    public ApiResponse<java.util.Map<String, Object>> importCommunities(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok("小区均价/建成年份导入完成", dataAdminService.importCommunities(file));
    }

    @PostMapping("/community-prices/import")
    public ApiResponse<java.util.Map<String, Object>> importCommunityPrices(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok("成交参考价导入完成", dataAdminService.importReferencePrices(file));
    }

    @PostMapping("/property-projects/import")
    public ApiResponse<java.util.Map<String, Object>> importPropertyProjects(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok("物业项目导入完成", dataAdminService.importPropertyProjects(file));
    }

    @PostMapping("/rent-references/import")
    public ApiResponse<java.util.Map<String, Object>> importRentReferences(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok("租赁参考价导入完成", dataAdminService.importRentReferences(file));
    }

    @PostMapping("/build-years/import")
    public ApiResponse<java.util.Map<String, Object>> importBuildYears(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok("竣工备案年份导入完成", dataAdminService.importBuildYears(file));
    }

    @PostMapping("/housing-listings/import")
    public ApiResponse<java.util.Map<String, Object>> importHousingListings(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok("二手房源导入完成", dataAdminService.importHousingListings(file));
    }

    @PostMapping("/feedback/{id}/triage")
    public ApiResponse<java.util.Map<String, Object>> triage(@PathVariable Long id) {
        return ApiResponse.ok("智能分诊完成", aiAssistantService.triageFeedback(id));
    }
}

