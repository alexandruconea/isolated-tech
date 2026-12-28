package com.evefarm.esi;

import com.evefarm.esi.dto.AffiliationDto;
import com.evefarm.esi.dto.AssetDto;
import com.evefarm.esi.dto.AssetNameDto;
import com.evefarm.esi.dto.BlueprintDto;
import com.evefarm.esi.dto.CharacterAttributesDto;
import com.evefarm.esi.dto.CharacterClonesDto;
import com.evefarm.esi.dto.CharacterLocationDto;
import com.evefarm.esi.dto.CharacterShipDto;
import com.evefarm.esi.dto.CharacterSkillsDto;
import com.evefarm.esi.dto.ContractDto;
import com.evefarm.esi.dto.ContractItemDto;
import com.evefarm.esi.dto.CorporationDivisionsDto;
import com.evefarm.esi.dto.CorporationInfoDto;
import com.evefarm.esi.dto.CorporationWalletDto;
import com.evefarm.esi.dto.IndustryJobDto;
import com.evefarm.esi.dto.LoyaltyOfferDto;
import com.evefarm.esi.dto.LoyaltyPointDto;
import com.evefarm.esi.dto.MarketHistoryDto;
import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.esi.dto.MarketPriceDto;
import com.evefarm.esi.dto.MiningLedgerDto;
import com.evefarm.esi.dto.SkillQueueDto;
import com.evefarm.esi.dto.StandingDto;
import com.evefarm.esi.dto.StationDto;
import com.evefarm.esi.dto.StructureDto;
import com.evefarm.esi.dto.TypeDetailsDto;
import com.evefarm.esi.dto.TypeGroupDto;
import com.evefarm.esi.dto.UniverseCategoryDto;
import com.evefarm.esi.dto.UniverseGroupDto;
import com.evefarm.esi.dto.UniverseNameDto;
import com.evefarm.esi.dto.UniverseTypeDto;
import com.evefarm.esi.dto.WalletJournalEntryDto;
import com.evefarm.esi.dto.WalletTransactionDto;
import com.evefarm.util.Http;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EsiAnswersTest {

    private record Asked(String request, String answer, Function<EsiHttpClient, Object> question, Object understood) {
        @Override
        public String toString() {
            return request;
        }
    }

    private static final String ASSETS = """
            [{"is_blueprint_copy": true, "is_singleton": true, "item_id": 1000000016835, "location_flag": "Hangar",
              "location_id": 60002959, "location_type": "station", "quantity": 1, "type_id": 3516}]""";
    private static final List<AssetDto> ASSET = List.of(new AssetDto(1000000016835L, 3516, 1, 60002959L, "station",
            "Hangar", true, true));
    private static final String NAMES = "[{\"item_id\": 12345, \"name\": \"Awesome Name\"}]";
    private static final List<AssetNameDto> NAME = List.of(new AssetNameDto(12345, "Awesome Name"));
    private static final String BLUEPRINTS = """
            [{"item_id": 1000000010495, "location_flag": "Hangar", "location_id": 60014719, "material_efficiency": 10,
              "quantity": -2, "runs": 15, "time_efficiency": 20, "type_id": 691}]""";
    private static final List<BlueprintDto> BLUEPRINT = List.of(new BlueprintDto(1000000010495L, 691, 60014719L,
            "Hangar", -2, 10, 20, 15));
    private static final String CONTRACTS = """
            [{"acceptor_id": 7, "assignee_id": 8, "availability": "personal", "buyout": 10000000000.01,
              "collateral": 5.5, "contract_id": 1, "date_accepted": "2017-06-07T13:12:32Z",
              "date_completed": "2017-06-08T13:12:32Z", "date_expired": "2017-06-13T13:12:32Z",
              "date_issued": "2017-06-06T13:12:32Z", "days_to_complete": 0, "end_location_id": 60014720,
              "for_corporation": true, "issuer_corporation_id": 456, "issuer_id": 123, "price": 1000000.01,
              "reward": 0.01, "start_location_id": 60014719, "status": "outstanding", "title": "Ore",
              "type": "item_exchange", "volume": 0.02}]""";
    private static final List<ContractDto> CONTRACT = List.of(new ContractDto(1, "item_exchange", "outstanding", "Ore",
            5.5, 1000000.01, 0.01, 0.02, "2017-06-06T13:12:32Z", "2017-06-13T13:12:32Z", "2017-06-08T13:12:32Z", true,
            123, 8, 7, 60014719L, 60014720L, "2017-06-07T13:12:32Z"));
    private static final String CONTRACT_ITEMS = """
            [{"is_included": true, "is_singleton": false, "quantity": 1, "raw_quantity": -2, "record_id": 123456,
              "type_id": 587}]""";
    private static final List<ContractItemDto> CONTRACT_ITEM = List.of(new ContractItemDto(123456, 587, 1, -2, true));
    private static final String JOBS = """
            [{"activity_id": 1, "blueprint_id": 1015116533326, "blueprint_location_id": 60006382,
              "blueprint_type_id": 2047, "cost": 118.01, "duration": 548, "end_date": "2014-07-19T15:56:14Z",
              "facility_id": 60006382, "installer_id": 498338451, "job_id": 229136101, "licensed_runs": 200,
              "output_location_id": 60006383, "product_type_id": 2046, "runs": 3,
              "start_date": "2014-07-19T15:47:06Z", "status": "active"}]""";
    private static final List<IndustryJobDto> JOB = List.of(new IndustryJobDto(229136101, 1, 118.01, "active", 2047,
            2046, 3, 60006382L, 60006383L, "2014-07-19T15:47:06Z", "2014-07-19T15:56:14Z", 498338451L));
    private static final String JOURNAL = """
            [{"amount": -100000, "balance": 500000.4316, "context_id": 4, "context_id_type": "contract_id",
              "date": "2018-02-23T14:31:32Z", "description": "Contract Deposit", "first_party_id": 2112625428,
              "id": 89, "reason": "a reason", "ref_type": "contract_deposit", "second_party_id": 1000132,
              "tax": 1.5, "tax_receiver_id": 98000001}]""";
    private static final List<WalletJournalEntryDto> ENTRY = List.of(new WalletJournalEntryDto(89,
            "2018-02-23T14:31:32Z", "contract_deposit", -100000.0, 500000.4316, "Contract Deposit", "a reason",
            2112625428, 1000132, 1.5, 98000001));
    private static final String TRANSACTIONS = """
            [{"client_id": 54321, "date": "2016-10-24T09:00:00Z", "is_buy": true, "is_personal": true,
              "journal_ref_id": 67890, "location_id": 60014719, "quantity": 7, "transaction_id": 1234567890,
              "type_id": 587, "unit_price": 1.23}]""";
    private static final List<WalletTransactionDto> TRANSACTION = List.of(new WalletTransactionDto(1234567890,
            "2016-10-24T09:00:00Z", 587, 7, 1.23, 54321, 60014719L, true, true, 67890));
    private static final String CORPORATION_ORDERS = """
            [{"duration": 30, "escrow": 45.6, "is_buy_order": true, "issued": "2016-09-03T05:12:25Z",
              "issued_by": 2112625428, "location_id": 456, "min_volume": 1, "order_id": 123, "price": 33.3,
              "range": "station", "region_id": 124, "state": "expired", "type_id": 34, "volume_remain": 4422,
              "volume_total": 123456, "wallet_division": 3}]""";
    private static final List<MarketOrderDto> CORPORATION_ORDER = List.of(new MarketOrderDto(123, 34, 4422, 123456,
            33.3, true, 45.6, "expired", 456, "2016-09-03T05:12:25Z", 30, "station", 1L, 124L, null, false, 3));
    private static final String TYPE = """
            {"description": "The Rifter is a very powerful combat frigate", "group_id": 25, "name": "Rifter",
             "dogma_attributes": [{"attribute_id": 9, "value": 350}], "published": true, "type_id": 587,
             "volume": 27289}""";
    private static final String GROUP = """
            {"category_id": 6, "group_id": 25, "name": "Frigate", "published": true, "types": [587, 586]}""";
    private static final String CATEGORY = """
            {"category_id": 6, "groups": [25, 26], "name": "Ship", "published": true}""";
    private static final String IDS = """
            {"inventory_types": [{"id": 587, "name": "Rifter"}],
             "systems": [{"id": 30000145, "name": "New Caldari"}, {"id": 30000142, "name": "Jita"}]}""";

    private static HttpServer server;
    private static volatile String answer;
    private static volatile String request;

    @BeforeAll
    static void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String login = exchange.getRequestHeaders().getFirst("Authorization");
            String sent = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            request = exchange.getRequestMethod() + " " + inOrder(exchange.getRequestURI())
                    + (sent.isEmpty() ? "" : " " + sent) + (login == null ? "" : " as " + login.replace("Bearer ", ""));
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    private static String inOrder(URI address) {
        return address.getPath() + (address.getQuery() == null ? ""
                : Stream.of(address.getQuery().split("&")).sorted().collect(Collectors.joining("&", "?", "")));
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    static Stream<Asked> aboutACharacter() {
        return Stream.of(
                new Asked("GET /characters/1/assets/?page=1 as me", ASSETS,
                        esi -> new AssetsApi(esi).listAssets(1, "me"), ASSET),
                new Asked("POST /characters/1/assets/names/ [12345] as me", NAMES,
                        esi -> new AssetsApi(esi).resolveNames(1, "me", List.of(12345L)), NAME),
                new Asked("GET /characters/1/implants/ as me", "[22118, 22119]",
                        esi -> new ClonesApi(esi).listImplants(1, "me"), List.of(22118, 22119)),
                new Asked("GET /characters/1/clones/ as me", """
                        {"home_location": {"location_id": 1021348135816, "location_type": "structure"},
                         "jump_clones": [{"implants": [22118], "jump_clone_id": 12345, "location_id": 60003463,
                                          "location_type": "station", "name": "Spare"}],
                         "last_clone_jump_date": "2017-01-01T10:10:10Z"}""",
                        esi -> new ClonesApi(esi).getClones(1, "me"), new CharacterClonesDto(
                        new CharacterClonesDto.HomeLocation(1021348135816L), "2017-01-01T10:10:10Z",
                        List.of(new CharacterClonesDto.JumpClone(12345, 60003463L, "Spare", List.of(22118))))),
                new Asked("GET /characters/1/contracts/?page=1 as me", CONTRACTS,
                        esi -> new ContractsApi(esi).listContracts(1, "me"), CONTRACT),
                new Asked("GET /characters/1/contracts/2/items/ as me", CONTRACT_ITEMS,
                        esi -> new ContractsApi(esi).listContractItems(1, 2, "me"), CONTRACT_ITEM),
                new Asked("GET /characters/1/industry/jobs/?include_completed=false as me", JOBS,
                        esi -> new IndustryApi(esi).listActiveJobs(1, "me"), JOB),
                new Asked("GET /characters/1/industry/jobs/?include_completed=true as me", JOBS,
                        esi -> new IndustryApi(esi).listJobsWithHistory(1, "me"), JOB),
                new Asked("GET /characters/1/blueprints/?page=1 as me", BLUEPRINTS,
                        esi -> new IndustryApi(esi).listBlueprints(1, "me"), BLUEPRINT),
                new Asked("GET /characters/1/mining/?page=1 as me", """
                        [{"date": "2017-09-19", "quantity": 7004, "solar_system_id": 30003707, "type_id": 17471}]""",
                        esi -> new IndustryApi(esi).listMiningLedger(1, "me"),
                        List.of(new MiningLedgerDto("2017-09-19", 30003707, 17471, 7004))),
                new Asked("GET /characters/1/location/ as me", """
                        {"solar_system_id": 30002505, "structure_id": 1000000016989}""",
                        esi -> new LocationApi(esi).getLocation(1, "me"), new CharacterLocationDto(30002505)),
                new Asked("GET /characters/1/ship/ as me", """
                        {"ship_item_id": 1000000016991, "ship_name": "SPACESHIPS!!!", "ship_type_id": 1233}""",
                        esi -> new LocationApi(esi).getShip(1, "me"), new CharacterShipDto(1233)),
                new Asked("GET /characters/1/loyalty/points/ as me", """
                        [{"corporation_id": 123, "loyalty_points": 100}]""",
                        esi -> new LoyaltyApi(esi).readLoyaltyPoints(1, "me").points(),
                        List.of(new LoyaltyPointDto(123, 100))),
                new Asked("GET /characters/1/orders/ as me", """
                        [{"duration": 30, "is_buy_order": false, "is_corporation": true,
                          "issued": "2016-09-03T05:12:25Z", "location_id": 456, "order_id": 123, "price": 33.3,
                          "range": "region", "region_id": 124, "type_id": 34, "volume_remain": 4422,
                          "volume_total": 123456}]""", esi -> new MarketsApi(esi).listCharacterOrders(1, "me"),
                        List.of(new MarketOrderDto(123, 34, 4422, 123456, 33.3, false, null, null, 456,
                                "2016-09-03T05:12:25Z", 30, "region", null, 124L, null, true, null))),
                new Asked("GET /characters/1/orders/history/?page=1 as me", CORPORATION_ORDERS,
                        esi -> new MarketsApi(esi).listCharacterOrderHistory(1, "me"), CORPORATION_ORDER),
                new Asked("GET /characters/1/skills/ as me", """
                        {"skills": [{"active_skill_level": 3, "skill_id": 5, "skillpoints_in_skill": 10000,
                                     "trained_skill_level": 4}], "total_sp": 20000, "unallocated_sp": 300}""",
                        esi -> new SkillsApi(esi).getSkills(1, "me"), new CharacterSkillsDto(20000, 300L,
                        List.of(new CharacterSkillsDto.Skill(5, 10000, 4, 3)))),
                new Asked("GET /characters/1/skillqueue/ as me", """
                        [{"finish_date": "2016-06-29T10:47:00Z", "finished_level": 3, "queue_position": 2,
                          "skill_id": 5, "start_date": "2016-06-29T10:46:00Z"}]""",
                        esi -> new SkillsApi(esi).getSkillQueue(1, "me"),
                        List.of(new SkillQueueDto(5, 3, 2, "2016-06-29T10:47:00Z"))),
                new Asked("GET /characters/1/attributes/ as me", """
                        {"accrued_remap_cooldown_date": "2017-06-29T10:47:00Z", "bonus_remaps": 2, "charisma": 20,
                         "intelligence": 21, "last_remap_date": "2016-06-29T10:47:00Z", "memory": 22,
                         "perception": 23, "willpower": 24}""", esi -> new SkillsApi(esi).getAttributes(1, "me"),
                        new CharacterAttributesDto(20, 21, 22, 23, 24, 2, "2016-06-29T10:47:00Z",
                                "2017-06-29T10:47:00Z")),
                new Asked("GET /characters/1/standings/ as me", """
                        [{"from_id": 1000061, "from_type": "npc_corp", "standing": -0.5}]""",
                        esi -> new StandingsApi(esi).listStandings(1, "me"),
                        List.of(new StandingDto(1000061, "npc_corp", -0.5))),
                new Asked("GET /characters/1/wallet/ as me", "29500.01",
                        esi -> new WalletApi(esi).getBalance(1, "me"), 29500.01),
                new Asked("GET /characters/1/wallet/journal/?page=1 as me", JOURNAL,
                        esi -> new WalletApi(esi).listJournal(1, "me"), ENTRY),
                new Asked("GET /characters/1/wallet/transactions/ as me", TRANSACTIONS,
                        esi -> new WalletApi(esi).listTransactions(1, "me"), TRANSACTION));
    }

    static Stream<Asked> aboutACorporation() {
        return Stream.of(
                new Asked("POST /characters/affiliation/ [95538921]", """
                        [{"alliance_id": 434243723, "character_id": 95538921, "corporation_id": 109299958}]""",
                        esi -> new CorporationApi(esi).affiliations(List.of(95538921L)),
                        List.of(new AffiliationDto(95538921, 109299958))),
                new Asked("GET /characters/1/roles/ as me", "{\"roles\": [\"Director\", \"Station_Manager\"]}",
                        esi -> new CorporationApi(esi).roles(1, "me"), List.of("Director", "Station_Manager")),
                new Asked("GET /characters/1/roles/ as me", "{}",
                        esi -> new CorporationApi(esi).roles(1, "me"), List.of()),
                new Asked("GET /corporations/9/", """
                        {"alliance_id": 434243723, "ceo_id": 180548812, "member_count": 656, "name": "C C P",
                         "tax_rate": 0.256, "ticker": "-CCP-"}""", esi -> new CorporationApi(esi).corporation(9),
                        new CorporationInfoDto("C C P", "-CCP-", 180548812L)),
                new Asked("GET /corporations/9/wallets/ as me", "[{\"balance\": 123.45, \"division\": 1}]",
                        esi -> new CorporationApi(esi).wallets(9, "me"), List.of(new CorporationWalletDto(1, 123.45))),
                new Asked("GET /corporations/9/wallets/3/journal/?page=1 as me", JOURNAL,
                        esi -> new CorporationApi(esi).journal(9, 3, "me"), ENTRY),
                new Asked("GET /corporations/9/wallets/3/transactions/ as me",
                        TRANSACTIONS.replace("\"is_personal\": true,", ""),
                        esi -> new CorporationApi(esi).transactions(9, 3, "me"),
                        List.of(new WalletTransactionDto(1234567890, "2016-10-24T09:00:00Z", 587, 7, 1.23, 54321,
                                60014719L, true, false, 67890))),
                new Asked("GET /corporations/9/divisions/ as me", """
                        {"hangar": [{"division": 1, "name": "Awesome Hangar 1"}], "wallet": [{"division": 1}]}""",
                        esi -> new CorporationApi(esi).divisions(9, "me"), new CorporationDivisionsDto(
                        List.of(new CorporationDivisionsDto.Division(1, "Awesome Hangar 1")),
                        List.of(new CorporationDivisionsDto.Division(1, null)))),
                new Asked("GET /corporations/9/assets/?page=1 as me", ASSETS,
                        esi -> new CorporationApi(esi).assets(9, "me"), ASSET),
                new Asked("POST /corporations/9/assets/names/ [12345] as me", NAMES,
                        esi -> new CorporationApi(esi).assetNames(9, "me", List.of(12345L)), NAME),
                new Asked("GET /corporations/9/orders/?page=1 as me", CORPORATION_ORDERS,
                        esi -> new CorporationApi(esi).orders(9, "me"), CORPORATION_ORDER),
                new Asked("GET /corporations/9/orders/history/?page=1 as me", CORPORATION_ORDERS,
                        esi -> new CorporationApi(esi).orderHistory(9, "me"), CORPORATION_ORDER),
                new Asked("GET /corporations/9/contracts/?page=1 as me", CONTRACTS,
                        esi -> new CorporationApi(esi).contracts(9, "me"), CONTRACT),
                new Asked("GET /corporations/9/contracts/2/items/ as me", CONTRACT_ITEMS,
                        esi -> new CorporationApi(esi).contractItems(9, 2, "me"), CONTRACT_ITEM),
                new Asked("GET /corporations/9/industry/jobs/?include_completed=true&page=1 as me", JOBS,
                        esi -> new CorporationApi(esi).industryJobs(9, "me"), JOB),
                new Asked("GET /corporations/9/blueprints/?page=1 as me", BLUEPRINTS,
                        esi -> new CorporationApi(esi).blueprints(9, "me"), BLUEPRINT));
    }

    static Stream<Asked> aboutTheUniverse() {
        return Stream.of(
                new Asked("GET /universe/types/587/", TYPE, esi -> new UniverseApi(esi).getType(587),
                        new UniverseTypeDto(587, "Rifter", 25, 27289.0)),
                new Asked("GET /universe/groups/25/", GROUP, esi -> new UniverseApi(esi).getGroup(25),
                        new UniverseGroupDto(25, "Frigate", 6)),
                new Asked("GET /universe/categories/6/", CATEGORY, esi -> new UniverseApi(esi).getCategory(6),
                        new UniverseCategoryDto(6, "Ship")),
                new Asked("GET /universe/stations/60000277/", """
                        {"name": "Jakanerva III - Moon 15 - Prompt Delivery Storage", "owner": 1000003,
                         "station_id": 60000277, "system_id": 30000148, "type_id": 1531}""",
                        esi -> new UniverseApi(esi).getStation(60000277), new StationDto(
                        "Jakanerva III - Moon 15 - Prompt Delivery Storage", 30000148, 1531L)),
                new Asked("GET /universe/structures/1021348135816/ as me", """
                        {"name": "V-3YG7 VI - The Capital", "owner_id": 109299958, "solar_system_id": 30000142,
                         "type_id": 35834}""", esi -> new UniverseApi(esi).getStructure(1021348135816L, "me"),
                        new StructureDto("V-3YG7 VI - The Capital", 30000142, 35834L)),
                new Asked("POST /universe/ids/ [\"jita\"]", IDS,
                        esi -> new UniverseApi(esi).resolveSolarSystemId("jita"), Optional.of(30000142L)),
                new Asked("POST /universe/ids/ [\"Nowhere\"]", "{}",
                        esi -> new UniverseApi(esi).resolveSolarSystemId("Nowhere"), Optional.empty()),
                new Asked("GET /universe/systems/30000001/", """
                        {"name": "Tanoo", "planets": [{"moons": [40000004], "planet_id": 40000002},
                         {"asteroid_belts": [40000003, 40000005], "planet_id": 40000006}],
                         "system_id": 30000001}""", esi -> new UniverseApi(esi).getAsteroidBeltIds(30000001),
                        List.of(40000003L, 40000005L)),
                new Asked("GET /universe/asteroid_belts/40000003/", """
                        {"name": "Tanoo I - Asteroid Belt 1", "system_id": 30000001}""",
                        esi -> new UniverseApi(esi).getAsteroidBeltName(40000003), "Tanoo I - Asteroid Belt 1"),
                new Asked("POST /universe/names/ [30000142]", """
                        [{"category": "solar_system", "id": 30000142, "name": "Jita"}]""",
                        esi -> new UniverseApi(esi).resolveNames(List.of(30000142L)),
                        List.of(new UniverseNameDto(30000142, "Jita", "solar_system"))),
                new Asked("GET /universe/categories/6/", CATEGORY,
                        esi -> new SkillCatalogApi(esi).listGroupIds(6), List.of(25, 26)),
                new Asked("GET /universe/groups/25/", GROUP, esi -> new SkillCatalogApi(esi).getGroup(25),
                        new TypeGroupDto("Frigate", true, List.of(587, 586))),
                new Asked("GET /universe/types/587/", TYPE, esi -> new SkillCatalogApi(esi).getType(587),
                        new TypeDetailsDto(587, "Rifter", "The Rifter is a very powerful combat frigate", true,
                                27289.0, List.of(new TypeDetailsDto.DogmaAttribute(9, 350)))),
                new Asked("POST /universe/names/ [587]", """
                        [{"category": "inventory_type", "id": 587, "name": "Rifter"}]""",
                        esi -> new SkillCatalogApi(esi).resolveNames(List.of(587)), Map.of(587, "Rifter")),
                new Asked("POST /universe/ids/ [\"RIFTER\"]", IDS,
                        esi -> new SkillCatalogApi(esi).resolveTypeIds(List.of("RIFTER")), Map.of("rifter", 587)));
    }

    static Stream<Asked> aboutTheMarket() {
        return Stream.of(
                new Asked("GET /markets/prices/", """
                        [{"adjusted_price": 306988.09, "average_price": 306292.67, "type_id": 32772},
                         {"adjusted_price": 5.5, "type_id": 32773}]""", esi -> new MarketsApi(esi).listPrices(),
                        List.of(new MarketPriceDto(32772, 306292.67, 306988.09), new MarketPriceDto(32773, null, 5.5))),
                new Asked("GET /markets/10000002/history/?type_id=34", """
                        [{"average": 5.25, "date": "2015-05-01", "highest": 5.27, "lowest": 5.11, "order_count": 2267,
                          "volume": 16276782035}]""", esi -> new MarketsApi(esi).listRegionHistory(10000002, 34),
                        List.of(new MarketHistoryDto("2015-05-01", 16276782035L, 5.25, 5.27, 5.11, 2267))),
                new Asked("GET /markets/10000002/orders/?order_type=all&page=1&type_id=34", """
                        [{"duration": 90, "is_buy_order": false, "issued": "2016-09-03T05:12:25Z",
                          "location_id": 60005599, "min_volume": 1, "order_id": 4623824223, "price": 9.9,
                          "range": "region", "system_id": 30000053, "type_id": 34, "volume_remain": 1296000,
                          "volume_total": 2000000}]""", esi -> new MarketsApi(esi).listRegionOrders(10000002, 34),
                        List.of(new MarketOrderDto(4623824223L, 34, 1296000, 2000000, 9.9, false, null, null, 60005599,
                                "2016-09-03T05:12:25Z", 90, "region", 1L, null, 30000053L, false, null))),
                new Asked("GET /markets/19000001/history/?type_id=44992", "[]",
                        esi -> new MarketsApi(esi).listRegionHistory(10000002, 44992), List.of()),
                new Asked("GET /markets/19000001/orders/?order_type=sell&page=1&type_id=44992", "[]",
                        esi -> new MarketsApi(esi).listRegionOrders(10000002, 44992, "sell"), List.of()),
                new Asked("GET /industry/systems/", """
                        [{"cost_indices": [{"activity": "invention", "cost_index": 0.0048},
                                           {"activity": "manufacturing", "cost_index": 0.05}],
                          "solar_system_id": 30011392}]""", esi -> new IndustryIndexApi(esi).listCostIndices(),
                        Map.of(30011392L, Map.of("invention", 0.0048, "manufacturing", 0.05))),
                new Asked("GET /loyalty/stores/9/offers/", """
                        [{"isk_cost": 0, "lp_cost": 100, "offer_id": 1, "quantity": 1, "required_items": [],
                          "type_id": 123},
                         {"ak_cost": 35000, "isk_cost": 1000, "lp_cost": 200, "offer_id": 2, "quantity": 10,
                          "required_items": [{"quantity": 11, "type_id": 1234}], "type_id": 1235}]""",
                        esi -> new LoyaltyApi(esi).listStoreOffers(9),
                        List.of(new LoyaltyOfferDto(1, 123, 1, 100, 0, 0, List.of()),
                                new LoyaltyOfferDto(2, 1235, 10, 200, 1000, 35000,
                                        List.of(new LoyaltyOfferDto.RequiredItemDto(1234, 11))))),
                new Asked("GET /corporations/npccorps/", "[1000001, 1000002]",
                        esi -> new LoyaltyApi(esi).listNpcCorporationIds(), List.of(1000001L, 1000002L)));
    }

    @ParameterizedTest
    @MethodSource({"aboutACharacter", "aboutACorporation", "aboutTheUniverse", "aboutTheMarket"})
    void everyQuestionGoesToItsPlaceAndItsAnswerIsUnderstood(Asked asked) {
        answer = asked.answer();
        EsiHttpClient esi = new EsiHttpClient("http://127.0.0.1:" + server.getAddress().getPort(), new EsiLimits(),
                Http.Limits.USUAL);

        assertEquals(asked.understood(), asked.question().apply(esi));

        assertEquals(asked.request(), request);
    }
}
