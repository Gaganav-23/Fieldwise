/* =========================================================
   FieldWise — Interactive Crop Doctor & Disease Library
   ========================================================= */

(() => {
    'use strict';

    // ── About the Crop Editorial Profiles ──────────────────
    const CROP_PROFILES = {
        All: {
            title: 'About FieldWise Plantation Crops',
            botanical: 'Areca catechu · Theobroma cacao · Piper nigrum',
            summary: 'FieldWise focuses on three complementary plantation crops often grown together in multi-tier tropical agroforestry systems: tall Arecanut palms forming the upper canopy, shade-loving Cocoa trees in the mid-story, and climbing Black Pepper vines trained on support trees. Select a crop above to explore its growth profile and curated management guidance.',
            climate: 'Humid tropical tracts with seasonal monsoon rain and well-drained organic-rich soils.',
            watchouts: 'Monsoon fungal blights (Phytophthora), root/stem rots in waterlogged basins, and dry-season moisture stress.',
            sources: 'Curated from ICAR-CPCRI and ICAR-IISR extension bulletins and Good Agricultural Practices.'
        },
        Arecanut: {
            title: 'About Arecanut',
            botanical: 'Areca catechu',
            summary: 'A tall, slender, single-stemmed tropical palm grown widely across humid coastal and high-rainfall plantation belts for its betel nut kernels. Clusters of green nuts develop inside protective spathes high in the crown beneath a tuft of pinnate fronds. Because palms grow close together in high-rainfall zones, managing soil drainage, canopy airflow, and bunch health during monsoon rains is central to plantation care.',
            climate: 'Warm humid tropics; thrives in deep, well-drained lateritic or loamy soils with ~75 cm monsoon drainage channels.',
            watchouts: 'Fruit rot (Koleroga) and bud/crown rot during monsoon rains; spindle bug, mites, and sun scorch during dry transitions.',
            sources: 'ICAR-CPCRI Arecanut Cultivation Practices, Disease Management Strategies & Extension Folders.'
        },
        Cocoa: {
            title: 'About Cocoa',
            botanical: 'Theobroma cacao',
            summary: 'A small, shade-loving understory tree commonly intercropped beneath Arecanut or Coconut palms. Unlike trees that flower on young twigs, cocoa produces flowers and large, ribbed pods directly on its main trunk and older branches (cauliflory). Each mature pod holds 30–40 pulp-covered beans used to make chocolate and cocoa butter, making pod health and canopy humidity management vital.',
            climate: '15–39°C (~25°C optimum) with steady moisture, organic mulch, and well-drained clay or sandy loam soils.',
            watchouts: 'Black pod rot and stem canker during heavy rains, vascular streak dieback on flushes, mirid bugs, and rodent pod damage.',
            sources: 'ICAR-CPCRI Cocoa Guide (2018), Cocoa Note Book (TB 144) & Pest Management Publications.'
        },
        Pepper: {
            title: 'About Black Pepper',
            botanical: 'Piper nigrum',
            summary: 'A perennial woody climbing vine trained onto support standards such as silver oak, erythrina, or mature arecanut palms. It produces heart-shaped glossy leaves and long hanging spikes studded with small green berries that mature and dry into black or white pepper. Because its shallow feeder roots sit near the soil surface, avoiding waterlogging around the vine collar is critical to preventing sudden wilt.',
            climate: '23–32°C (~28°C ideal), pH 5.5–6.5, and shaded multi-tier canopies with rapid surface water runoff.',
            watchouts: 'Phytophthora foot rot (quick wilt) in stagnant monsoon soil, slow decline nematode complexes, and pollu beetle on spikes.',
            sources: 'ICAR-IISR Good Agricultural Practices for Black Pepper & ICAR-AICRP on Spices Pamphlets.'
        }
    };

    // ── Built-in 54-Record Library Fallback (matches 15 CSVs) ──
    // Automatically overridden if GET /api/encyclopedia returns 200 OK.
    const FALLBACK_ENCYCLOPEDIA = [
        // Arecanut Diseases (11)
        { crop: 'Arecanut', category: 'Disease', title: 'Fruit rot (Koleroga / Mahali)', parts: 'Nuts; Fruit bunches', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Water-soaked lesions near the nut base turning dull or dark green, causing premature nut shedding and mummification during cool, humid monsoon spells.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Bud rot and Crown rot', parts: 'Spindle leaf; Growing bud; Crown', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Withering and yellowing of the central spear leaf that pulls out easily with a foul-smelling rotten base, or yellowing outer crown leaves.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Basal stem rot (Anabe roga / Foot rot)', parts: 'Stem base; Roots; Leaves', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Outer leaf yellowing progressing inward with drooping fronds, dull brown oozing patch at the trunk base, and bracket-like fungal fruiting bodies.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Yellow Leaf Disease (YLD)', parts: 'Leaves; Root tips; Kernels', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Yellowing from leaflet tips along margins toward midrib with tip necrosis, stiff pointed smaller leaves, darkened root tips, and blackish nut kernels.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Inflorescence dieback and Button shedding', parts: 'Inflorescence; Female flowers / Buttons', stage: 'Flowering', org: 'ICAR-CPCRI', summary: 'Yellowing and dark brown drying of flower rachillae from the tip downward followed by premature shedding of female flowers during warm dry weather.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Stem bleeding', parts: 'Trunk / Stem', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Discolored trunk depressions that crack and ooze dark reddish-brown liquid drying into dark crusts, often worsened by poor drainage.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Band (Hidimundige)', parts: 'Leaves; Crown; Stem', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Small crinkled dark-green brittle leaves, tapering upper stem, and shortened internodes linked to subsoil hardpan, waterlogging, or soil acidity.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Seedling dieback / Collar rot', parts: 'Seedling stem; Collar; Petioles', stage: 'Seedling', org: 'ICAR-CPCRI', summary: 'Dark brown to black water-soaked lesions on nursery seedling collars or petioles during wet weather, causing wilting and defoliation.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Leaf blight / Anthracnose / Leaf spot', parts: 'Leaves; Leaflets', stage: 'Seedling', org: 'ICAR-CPCRI', summary: 'Small brown or dark sunken spots with yellow borders on leaflets that coalesce into dry papery patches and cause premature leaf drying.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Bacterial leaf stripe', parts: 'Leaves / Leaf lamina', stage: 'Vegetative', org: 'ICAR Plantation Records', summary: 'Narrow linear water-soaked translucent stripes running along the leaf blade that may exude bacterial ooze in damp weather before browning.' },
        { crop: 'Arecanut', category: 'Disease', title: 'Sun scorch and stem breaking', parts: 'Exposed trunk / Stem', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Yellowing to brown scorching on sun-exposed south-west stem surfaces, bark cracking, and structural weakening that risks stem snapping.' },
        // Arecanut Cultivation (2)
        { crop: 'Arecanut', category: 'Cultivation', title: 'Primary & secondary nursery raising', parts: 'Seed nuts; Sprouts; Nursery seedlings', stage: 'Seedling', org: 'ICAR-CPCRI', summary: 'Select >35 g ripe nuts from healthy mother palms, sow 5 cm apart stalk-end up in sand beds, and transplant 3-month sprouts at 30×30 cm.' },
        { crop: 'Arecanut', category: 'Cultivation', title: 'Field spacing, pit preparation & planting', parts: 'Whole palm; Stem; Root collar', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Plant 12–18 month seedlings at collar level (2.7×2.7 m or 3.3×3.3 m for intercropping) with N–S rows angled 35° West and stem sun-scorch protection.' },
        // Arecanut Pests (4)
        { crop: 'Arecanut', category: 'Pest', title: 'Spindle bug (Carvalhoia arecae)', parts: 'Tender spindle; Inner young leaves; Axils', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Narrow dark brown/black streaks and tattered split holes along newly opening fronds with small reddish-black bugs hiding inside leaf axils.' },
        { crop: 'Arecanut', category: 'Pest', title: 'White grub / Root grub (Leucopholis spp.)', parts: 'Feeder roots; Root zone; Crown leaves', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Premature outer leaf yellowing, loose rocking palms, chewed feeder roots, and thick C-shaped creamy white grubs in the root zone.' },
        { crop: 'Arecanut', category: 'Pest', title: 'Mites & crown/nut pests', parts: 'Leaf undersides; Young buttons and nuts', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Yellow-brown or bronze speckling on leaf undersides, fine dusty webbing, and scarred/russeted young nuts during hot, dry summer spells.' },
        { crop: 'Arecanut', category: 'Pest', title: 'Emerging defoliators (Acria sp. & caterpillars)', parts: 'Leaves; Leaflets; Crown foliage', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Irregular chewed leaflet holes, skeletonized blades, silken webbing binding leaflets together, and dark frass pellets on fronds.' },
        // Arecanut Nutrition (2)
        { crop: 'Arecanut', category: 'Nutrition', title: 'Annual NPK & organic manure schedule', parts: 'Root basin; Whole palm', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Bearing palm schedule: 100 g N, 40 g P2O5, 140 g K2O plus 12 kg green leaf manure and 12 kg compost/palm in two moist-soil splits.' },
        { crop: 'Arecanut', category: 'Nutrition', title: 'Soil/leaf sampling, liming & YLD nutrient care', parts: 'Leaves; Root basin', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Diagnostic soil and leaf sampling prior to adjusting lime/dolomite, superphosphate, potassium, and organic matter for acidic or YLD gardens.' },
        // Arecanut Irrigation (2)
        { crop: 'Arecanut', category: 'Irrigation', title: 'Seasonal dry-month irrigation cadence', parts: 'Root basin; Buttons / Nuts', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Progressive dry-season watering (every 7 days Nov–Dec, 6 days Jan–Feb, 4 days Mar–May) paired with organic basin mulching to prevent shedding.' },
        { crop: 'Arecanut', category: 'Irrigation', title: 'Monsoon drainage & flood containment', parts: 'Basin; Root zone', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Clear ~75 cm deep drainage channels ahead of heavy monsoon rains and prevent runoff water from carrying soil pathogens between palm basins.' },

        // Cocoa Diseases (9)
        { crop: 'Cocoa', category: 'Disease', title: 'Black pod rot', parts: 'Pods (all stages); Beans', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Rapidly expanding dark brown to black water-soaked lesions on pods, often with whitish fungal growth in >85% humidity, leading to pod rot and mummification.' },
        { crop: 'Cocoa', category: 'Disease', title: 'Stem canker (Phytophthora canker)', parts: 'Main trunk; Jorquette; Branches; Cushions', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Bark lesions on trunk, branches, or flower cushions with reddish-brown ooze and internal wood discoloration that can girdle branches.' },
        { crop: 'Cocoa', category: 'Disease', title: 'Charcoal pod rot', parts: 'Pods (all stages); Beans', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Pods turn dark brown to dull black with a dry charred appearance and dusty dark spore masses, often starting around rodent or insect wounds.' },
        { crop: 'Cocoa', category: 'Disease', title: 'Vascular Streak Dieback (VSD)', parts: 'Leaves; Twigs; Branches; Xylem', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Yellowing of flush leaves with green islands, premature leaf drop, swollen lenticels, and dark brown streaks inside split branch wood.' },
        { crop: 'Cocoa', category: 'Disease', title: 'White thread blight', parts: 'Leaves; Twigs; Young branches', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'White fungal threads growing along twigs and leaf undersides with dead brown leaves left hanging suspended on fungal strands under dense shade.' },
        { crop: 'Cocoa', category: 'Disease', title: 'Colletotrichum pod rot / Anthracnose', parts: 'Immature pods; Pod stalk; Leaves', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Dark brown or black sunken lesions on immature pods or pod stalks surrounded by yellowing tissue, causing shrunken mummified pods.' },
        { crop: 'Cocoa', category: 'Disease', title: 'Seedling blight / Dieback', parts: 'Seedling leaves; Stem; Sprouts', stage: 'Seedling', org: 'ICAR-CPCRI', summary: 'Shoot tip dieback, leaf blight spots, or stem lesions in humid nurseries leading to seedling wilting and damping-off losses.' },
        { crop: 'Cocoa', category: 'Disease', title: 'Cherelle wilt', parts: 'Young cherelles / Immature pods', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Young cocoa pods stop growing, shrivel, turn yellow to dark brown/black, and dry on the tree; distinguish physiological thinning from rot.' },
        { crop: 'Cocoa', category: 'Disease', title: 'Zinc deficiency', parts: 'Young leaves; Twigs', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Small, narrow, distorted, or sickle-shaped young leaves (little-leaf/rosette appearance) accompanied by chlorosis when zinc uptake is limited.' },
        // Cocoa Cultivation (2)
        { crop: 'Cocoa', category: 'Cultivation', title: 'Site suitability, multi-clone planting & establishment', parts: 'Young plants; Grafts; Root zone', stage: 'Seedling', org: 'ICAR-CPCRI', summary: 'Plant 4–5 month seedlings or elite multi-clone grafts into well-drained loam at monsoon onset with staking, mulching, and wind protection.' },
        { crop: 'Cocoa', category: 'Cultivation', title: 'Shade regulation, chupon removal & pruning', parts: 'Canopy; Trunk chupons; Branches', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Provide ~50% shade during establishment, regulate mature overhead shade for airflow, and prune basal chupons and crowded branches.' },
        // Cocoa Pests (3)
        { crop: 'Cocoa', category: 'Pest', title: 'Tea mosquito bug / mirids', parts: 'Young pods; Cherelles; Tender shoots', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Round dark water-soaked spots turning into sunken corky scabs on young pods, plus blackened wilting shoot flushes from sap-sucking punctures.' },
        { crop: 'Cocoa', category: 'Pest', title: 'Mealybugs, scale insects & pod borers', parts: 'Pods; Stalks; Flower cushions; Shoots', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'White cottony insect clusters on cushions/stalks, sticky honeydew with black sooty mold, or bore holes with frass on pods and shoots.' },
        { crop: 'Cocoa', category: 'Pest', title: 'Rodents & vertebrate pod damage', parts: 'Maturing pods; Beans', stage: 'Harvest', org: 'ICAR-CPCRI', summary: 'Large ragged gnawed holes through pod husks with scooped-out pulp and beans, inviting secondary fungal rots; harvest ripe pods promptly.' },
        // Cocoa Nutrition (2)
        { crop: 'Cocoa', category: 'Nutrition', title: 'Annual NPK split application & manuring', parts: 'Active root zone', stage: 'Fruiting', org: 'ICAR-CPCRI', summary: 'Mature benchmark of 100 g N, 40 g P2O5, 140 g K2O/tree/year split pre- and post-monsoon in active root zones alongside organic manures.' },
        { crop: 'Cocoa', category: 'Nutrition', title: 'Soil/leaf sampling & micronutrient care', parts: 'Leaves; Root basin', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Use CPCRI soil and leaf sampling protocols before correcting zinc or micronutrient shortfalls.' },
        // Cocoa Irrigation (2)
        { crop: 'Cocoa', category: 'Irrigation', title: 'Summer irrigation intervals & drip care', parts: 'Root zone; Flowering cushions; Pods', stage: 'Flowering', org: 'ICAR-CPCRI', summary: 'Maintain steady dry-season moisture (~175 L every 5 days in basins or ~20 L/day drip) to support flowering, cherelle retention, and pod fill.' },
        { crop: 'Cocoa', category: 'Irrigation', title: 'Monsoon drainage & basin mulching', parts: 'Basin; Root zone', stage: 'Vegetative', org: 'ICAR-CPCRI', summary: 'Keep drains open to prevent standing water around roots and cushions during heavy rains, and apply organic husk/leaf mulch post-monsoon.' },

        // Black Pepper Diseases (7)
        { crop: 'Pepper', category: 'Disease', title: 'Foot rot (Quick wilt)', parts: 'Collar / Main stem; Roots; Leaves; Spikes', stage: 'Fruiting', org: 'ICAR-IISR', summary: 'Water-soaked leaf lesions with feathery margins, blackened collar/stem rot, rapid vine wilting, spike shedding, and root decay in stagnant wet soil.' },
        { crop: 'Pepper', category: 'Disease', title: 'Slow decline (Slow wilt)', parts: 'Feeder roots; Leaves; Vines', stage: 'Vegetative', org: 'ICAR-IISR', summary: 'Gradual leaf yellowing, drooping, defoliation, and shoot-tip drying post-monsoon caused by nematode root galls and Phytophthora root rot.' },
        { crop: 'Pepper', category: 'Disease', title: 'Anthracnose (Pollu disease / Spike spot)', parts: 'Spikes / Berries; Leaves; Stems', stage: 'Fruiting', org: 'ICAR-IISR', summary: 'Leaf spots with yellow haloes, blackened shedding spikes, and hollow or shriveled berries often linked with pollu beetle feeding wounds.' },
        { crop: 'Pepper', category: 'Disease', title: 'Leaf rot and Blight (Nursery & Field)', parts: 'Leaves; Tender stems / Cuttings', stage: 'Seedling', org: 'ICAR-IISR', summary: 'Water-soaked sunken greyish-brown leaf patches sometimes bound by fungal threads and dark stem lesions in warm, humid nurseries.' },
        { crop: 'Pepper', category: 'Disease', title: 'Basal wilt', parts: 'Basal stem; Collar; Leaves', stage: 'Seedling', org: 'ICAR-IISR', summary: 'Collar lesions covered in white fungal mycelium and small round mustard-seed-like sclerotia near the soil line, leading to vine collapse.' },
        { crop: 'Pepper', category: 'Disease', title: 'Stunt disease (Viral mosaic / mottling)', parts: 'Leaves; Internodes; Vines', stage: 'Vegetative', org: 'ICAR-IISR', summary: 'Shortened internodes, small narrow crinkled leaves, and yellow-green mosaic mottling spread by infected cuttings and sap-sucking vectors.' },
        { crop: 'Pepper', category: 'Disease', title: 'Phyllody disease', parts: 'Spikes / Floral parts; Vines', stage: 'Flowering', org: 'ICAR-IISR', summary: 'Abnormal green leaf-like structures replace normal flowers on pepper spikes, producing distorted shoots with failure to set berries.' },
        // Black Pepper Cultivation (2)
        { crop: 'Pepper', category: 'Cultivation', title: 'Varieties, disease-free cuttings & standard spacing', parts: 'Rooted cuttings; Support standards', stage: 'Seedling', org: 'ICAR-IISR', summary: 'Plant healthy disease-free rooted cuttings on established live standards (~3×3 m spacing) at monsoon onset in pH 5.5–6.5 well-drained soils.' },
        { crop: 'Pepper', category: 'Cultivation', title: 'Vine training, shade pruning & sanitation', parts: 'Climbing shoots; Support canopy', stage: 'Vegetative', org: 'ICAR-IISR', summary: 'Train climbing shoots onto standards, regulate overhead shade so vines receive balanced light, and clear dead vine debris from basins.' },
        // Black Pepper Pests (2)
        { crop: 'Pepper', category: 'Pest', title: 'Pollu beetle (Longitarsus nigripennis)', parts: 'Spikes; Developing berries; Tender leaves', stage: 'Fruiting', org: 'ICAR-IISR', summary: 'Pinhead dark punctures on young green berries and tender leaves; berries turn black, hollow inside, and crumble easily when pressed.' },
        { crop: 'Pepper', category: 'Pest', title: 'Top-shoot borer, scale vectors & nematodes', parts: 'Terminal shoots; Stems; Feeder roots', stage: 'Vegetative', org: 'ICAR-IISR', summary: 'Dead blackened shoot tips with borer entry holes, waxy mealybugs or scale crusts on stems/leaves, and swollen galls on feeder roots.' },
        // Black Pepper Nutrition (2)
        { crop: 'Pepper', category: 'Nutrition', title: 'Organic manures, liming & split NPK schedule', parts: 'Vine basin (~30 cm radius)', stage: 'Fruiting', org: 'ICAR-IISR', summary: 'Bearing vine benchmark: NPK 50:50:150 g/vine/yr in May–Jun & Aug–Sep splits plus ~10 kg FYM, 1 kg neem cake, and lime on acidic soils.' },
        { crop: 'Pepper', category: 'Nutrition', title: 'Foliar micronutrient support at spike initiation', parts: 'Foliage; Spikes', stage: 'Flowering', org: 'ICAR-IISR', summary: 'Black-pepper-specific micronutrient foliar spray (5 g/L) at spike initiation and 2–3 months later aligned with deficiency diagnostics.' },
        // Black Pepper Irrigation (2)
        { crop: 'Pepper', category: 'Irrigation', title: 'Monsoon drainage & waterlogging prevention', parts: 'Vine collar; Root zone', stage: 'Vegetative', org: 'ICAR-IISR', summary: 'Ensure rapid surface and subsurface drainage around vine collars so stagnant monsoon water does not trigger Phytophthora foot rot.' },
        { crop: 'Pepper', category: 'Irrigation', title: 'Dry-season moisture & organic basin mulching', parts: 'Vine basin; Spikes / Berries', stage: 'Fruiting', org: 'ICAR-IISR', summary: 'Apply dry-leaf organic mulch after rains to conserve moisture and moderate soil temperature, plus supplemental watering during dry spells.' }
    ];

    // ── DOM Elements ────────────────────────────────────────
    const navDoctorBtn = document.getElementById('navDoctorBtn');
    const navLibraryBtn = document.getElementById('navLibraryBtn');
    const startDetectingBtn = document.getElementById('startDetectingBtn');
    const brandLink = document.querySelector('[data-view-link="diagnose"]');

    const viewDiagnose = document.getElementById('viewDiagnose');
    const viewEncyclopedia = document.getElementById('viewEncyclopedia');
    const cropDoctorWorkspace = document.getElementById('cropDoctorWorkspace');
    const showcaseCards = document.querySelectorAll('[data-showcase-crop]');

    const cropPillGroup = document.getElementById('cropPillGroup');
    const stagePillGroup = document.getElementById('stagePillGroup');
    const cropInput = document.getElementById('crop');
    const stageInput = document.getElementById('growthStage');
    const symptomsInput = document.getElementById('symptoms');
    const farmForm = document.getElementById('farmForm');

    const cropError = document.getElementById('cropError');
    const stageError = document.getElementById('stageError');
    const symptomsError = document.getElementById('symptomsError');
    const imageError = document.getElementById('imageError');

    const uploadArea = document.getElementById('uploadArea');
    const imageInput = document.getElementById('imageInput');
    const imagePreview = document.getElementById('imagePreview');
    const previewImg = document.getElementById('previewImg');
    const previewFileName = document.getElementById('previewFileName');
    const removeImageBtn = document.getElementById('removeImageBtn');

    const submitBtn = document.getElementById('submitBtn');
    const spinner = document.getElementById('spinner');
    const btnText = document.getElementById('btnText');

    const idleState = document.getElementById('idleState');
    const loadingState = document.getElementById('loadingState');
    const errorState = document.getElementById('errorState');
    const resultState = document.getElementById('resultState');

    const stepVision = document.getElementById('stepVision');
    const stepVisionSub = document.getElementById('stepVisionSub');
    const stepRag = document.getElementById('stepRag');
    const stepGenerate = document.getElementById('stepGenerate');
    const loadingStageLabel = document.getElementById('loadingStageLabel');

    const errorAlert = document.getElementById('errorAlert');
    const responseCropLabel = document.getElementById('responseCropLabel');
    const sourceBadges = document.getElementById('sourceBadges');
    const reportSpecimenBox = document.getElementById('reportSpecimenBox');
    const reportSpecimenImg = document.getElementById('reportSpecimenImg');
    const responseBody = document.getElementById('responseBody');

    // Library elements
    const libraryCategoryPills = document.getElementById('libraryCategoryPills');
    const libraryCropPills = document.getElementById('libraryCropPills');
    const librarySearch = document.getElementById('librarySearch');
    const aboutCropCard = document.getElementById('aboutCropCard');
    const libraryGrid = document.getElementById('libraryGrid');
    const libraryEmpty = document.getElementById('libraryEmpty');

    // ── State ───────────────────────────────────────────────
    let selectedCrop = '';
    let selectedStage = 'Vegetative';
    let uploadedPreviewDataUrl = null;
    let progressTimers = [];

    let libraryRecords = FALLBACK_ENCYCLOPEDIA.slice();
    let libraryLoadedFromApi = false;
    let activeLibCategory = 'All';
    let activeLibCrop = 'All';

    // ── Navigation / View Switching ─────────────────────────
    function switchView(viewName, scrollTarget) {
        const isLibrary = viewName === 'encyclopedia';

        viewDiagnose.hidden = isLibrary;
        viewDiagnose.classList.toggle('active', !isLibrary);
        viewEncyclopedia.hidden = !isLibrary;
        viewEncyclopedia.classList.toggle('active', isLibrary);

        navDoctorBtn.classList.toggle('active', !isLibrary);
        navLibraryBtn.classList.toggle('active', isLibrary);

        if (isLibrary) {
            ensureLibraryData();
            renderLibrary();
        }

        if (scrollTarget) {
            requestAnimationFrame(() => {
                scrollTarget.scrollIntoView({ behavior: 'smooth', block: 'start' });
            });
        } else {
            window.scrollTo({ top: 0, behavior: 'smooth' });
        }
    }

    navDoctorBtn.addEventListener('click', () => {
        history.replaceState(null, '', '#diagnose');
        switchView('diagnose');
    });

    brandLink.addEventListener('click', event => {
        event.preventDefault();
        history.replaceState(null, '', '#diagnose');
        switchView('diagnose');
    });

    navLibraryBtn.addEventListener('click', () => {
        history.replaceState(null, '', '#encyclopedia');
        switchView('encyclopedia');
    });

    startDetectingBtn.addEventListener('click', () => {
        history.replaceState(null, '', '#diagnose');
        switchView('diagnose', cropDoctorWorkspace);
    });

    showcaseCards.forEach(card => {
        card.addEventListener('click', () => {
            selectCrop(card.dataset.showcaseCrop);
            cropDoctorWorkspace.scrollIntoView({ behavior: 'smooth', block: 'start' });
        });
    });

    // ── Pill Selectors (Crop & Growth Stage) ────────────────
    function selectCrop(cropValue) {
        selectedCrop = cropValue || '';
        cropInput.value = selectedCrop;
        cropPillGroup.querySelectorAll('.pill-choice').forEach(btn => {
            const match = btn.dataset.crop === selectedCrop;
            btn.classList.toggle('active', match);
            btn.setAttribute('aria-pressed', String(match));
        });
        showcaseCards.forEach(card => {
            card.classList.toggle('selected', card.dataset.showcaseCrop === selectedCrop);
        });
        if (selectedCrop) {
            cropError.classList.remove('visible');
        }
    }

    function selectStage(stageValue) {
        selectedStage = stageValue || '';
        stageInput.value = selectedStage;
        stagePillGroup.querySelectorAll('.pill-choice').forEach(btn => {
            const match = btn.dataset.stage === selectedStage;
            btn.classList.toggle('active', match);
            btn.setAttribute('aria-pressed', String(match));
        });
        if (selectedStage) {
            stageError.classList.remove('visible');
        }
    }

    cropPillGroup.addEventListener('click', event => {
        const btn = event.target.closest('[data-crop]');
        if (btn) selectCrop(btn.dataset.crop);
    });

    stagePillGroup.addEventListener('click', event => {
        const btn = event.target.closest('[data-stage]');
        if (btn) selectStage(btn.dataset.stage);
    });

    // ── Image Upload & Drag-and-Drop ────────────────────────
    const ALLOWED_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp']);
    const MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    uploadArea.addEventListener('click', () => imageInput.click());
    uploadArea.addEventListener('keydown', event => {
        if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault();
            imageInput.click();
        }
    });

    function handleSelectedFile(file) {
        imageError.classList.remove('visible');
        imageError.textContent = '';

        if (!file) return;

        if (!ALLOWED_TYPES.has(file.type)) {
            imageInput.value = '';
            imageError.textContent = 'Unsupported format. Please upload a JPG, PNG, or WebP image.';
            imageError.classList.add('visible');
            return;
        }
        if (file.size > MAX_IMAGE_BYTES) {
            imageInput.value = '';
            imageError.textContent = 'Image exceeds the 5 MB size limit.';
            imageError.classList.add('visible');
            return;
        }

        const reader = new FileReader();
        reader.onload = e => {
            uploadedPreviewDataUrl = e.target.result;
            previewImg.src = uploadedPreviewDataUrl;
            previewFileName.textContent = file.name;
            imagePreview.classList.add('visible');
            uploadArea.style.display = 'none';
        };
        reader.readAsDataURL(file);
    }

    imageInput.addEventListener('change', function () {
        handleSelectedFile(this.files[0]);
    });

    uploadArea.addEventListener('dragover', event => {
        event.preventDefault();
        uploadArea.classList.add('dragover');
    });

    uploadArea.addEventListener('dragleave', () => {
        uploadArea.classList.remove('dragover');
    });

    uploadArea.addEventListener('drop', event => {
        event.preventDefault();
        uploadArea.classList.remove('dragover');
        const file = event.dataTransfer.files[0];
        if (!file) return;

        const dt = new DataTransfer();
        dt.items.add(file);
        imageInput.files = dt.files;
        handleSelectedFile(file);
    });

    function clearUploadedImage() {
        imageInput.value = '';
        uploadedPreviewDataUrl = null;
        previewImg.src = '#';
        imagePreview.classList.remove('visible');
        uploadArea.style.display = 'block';
        imageError.classList.remove('visible');
    }

    removeImageBtn.addEventListener('click', clearUploadedImage);

    // ── Output Panel Helpers ────────────────────────────────
    function showPanelState(stateName) {
        [idleState, loadingState, errorState, resultState].forEach(el => {
            el.classList.toggle('active', el.id === stateName);
        });
    }

    function clearProgressTimers() {
        progressTimers.forEach(id => clearTimeout(id));
        progressTimers = [];
    }

    function startPipelineProgress(hasImage) {
        clearProgressTimers();
        [stepVision, stepRag, stepGenerate].forEach(el => {
            el.classList.remove('active', 'done');
        });

        if (hasImage) {
            stepVisionSub.textContent = 'Inspecting visible tissue features safely';
            stepVision.classList.add('active');
            loadingStageLabel.textContent = 'Step 1 of 3 · Gemini Vision';

            progressTimers.push(setTimeout(() => {
                stepVision.classList.remove('active');
                stepVision.classList.add('done');
                stepRag.classList.add('active');
                loadingStageLabel.textContent = 'Step 2 of 3 · Vector Search';
            }, 1300));

            progressTimers.push(setTimeout(() => {
                stepRag.classList.remove('active');
                stepRag.classList.add('done');
                stepGenerate.classList.add('active');
                loadingStageLabel.textContent = 'Step 3 of 3 · Generating Guidance';
            }, 2500));
        } else {
            stepVisionSub.textContent = 'Text-only consultation (no image attached)';
            stepVision.classList.add('done');
            stepRag.classList.add('active');
            loadingStageLabel.textContent = 'Step 2 of 3 · Vector Search';

            progressTimers.push(setTimeout(() => {
                stepRag.classList.remove('active');
                stepRag.classList.add('done');
                stepGenerate.classList.add('active');
                loadingStageLabel.textContent = 'Step 3 of 3 · Generating Guidance';
            }, 1100));
        }
    }

    // ── Form Submission (/api/scan or /api/chat) ────────────
    farmForm.addEventListener('submit', async event => {
        event.preventDefault();

        const cropVal = cropInput.value.trim();
        const stageVal = stageInput.value.trim();
        const symptomsVal = symptomsInput.value.trim();

        cropError.classList.toggle('visible', !cropVal);
        stageError.classList.toggle('visible', !stageVal);
        symptomsError.classList.toggle('visible', !symptomsVal);

        if (!cropVal || !stageVal || !symptomsVal) {
            return;
        }

        const hasImage = imageInput.files && imageInput.files.length > 0;
        const snapshotPreviewUrl = hasImage ? uploadedPreviewDataUrl : null;

        submitBtn.disabled = true;
        spinner.classList.add('visible');
        btnText.textContent = hasImage ? 'Scanning & Analyzing...' : 'Analyzing...';

        showPanelState('loadingState');
        startPipelineProgress(hasImage);

        try {
            let res;
            if (hasImage) {
                const formData = new FormData();
                formData.append('crop', cropVal);
                formData.append('growthStage', stageVal);
                formData.append('symptoms', symptomsVal);
                formData.append('image', imageInput.files[0]);

                res = await fetch('/api/scan', {
                    method: 'POST',
                    body: formData
                });
            } else {
                res = await fetch('/api/chat', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({
                        crop: cropVal,
                        growthStage: stageVal,
                        symptoms: symptomsVal
                    })
                });
            }

            let data = null;
            try {
                data = await res.json();
            } catch (_) {
                data = null;
            }

            if (!res.ok) {
                const msg = (data && data.error) ? data.error : ('Request failed with HTTP status ' + res.status);
                showErrorBanner(msg);
                return;
            }

            renderAdvisoryResult(data, cropVal, stageVal, snapshotPreviewUrl);
        } catch (_) {
            showErrorBanner('Unable to reach the FieldWise backend. Please verify the server is running and GEMINI_API_KEY is configured.');
        } finally {
            clearProgressTimers();
            submitBtn.disabled = false;
            spinner.classList.remove('visible');
            btnText.textContent = 'Analyze Specimen';
        }
    });

    function showErrorBanner(message) {
        errorAlert.textContent = message;
        showPanelState('errorState');
    }

    function renderAdvisoryResult(data, fallbackCrop, fallbackStage, specimenPreviewUrl) {
        const displayCrop = (data && data.crop) ? data.crop : fallbackCrop;
        const friendlyCrop = displayCrop === 'Pepper' ? 'Black Pepper' : displayCrop;
        const displayStage = (data && data.growthStage) ? data.growthStage : fallbackStage;

        responseCropLabel.textContent = friendlyCrop + ' — ' + displayStage + ' Stage';

        // Safe CPCRI / ICAR source attribution badges
        sourceBadges.textContent = '';
        const badges = [];
        if (data && Array.isArray(data.sources) && data.sources.length > 0) {
            data.sources.forEach(s => {
                if (typeof s === 'string' && s.trim()) badges.push(s.trim());
            });
        } else {
            badges.push(displayCrop === 'Pepper' ? 'ICAR-IISR Grounded' : 'ICAR-CPCRI Grounded');
            if (specimenPreviewUrl) {
                badges.push('Gemini Vision');
            }
            badges.push('Gemini Advisory');
        }

        badges.forEach(label => {
            const span = document.createElement('span');
            span.className = 'source-badge';
            span.textContent = label;
            sourceBadges.appendChild(span);
        });

        // Specimen preview in report
        if (specimenPreviewUrl) {
            reportSpecimenImg.src = specimenPreviewUrl;
            reportSpecimenBox.classList.add('visible');
        } else {
            reportSpecimenImg.src = '#';
            reportSpecimenBox.classList.remove('visible');
        }

        // Safely format Markdown response into structured editorial sections
        renderSafeMarkdownSections(responseBody, (data && data.response) ? data.response : '');

        showPanelState('resultState');
    }

    /**
     * Safely renders Markdown headings, paragraphs, bold inline emphasis, and bullet lists
     * using DOM nodes only (no innerHTML injection of untrusted model output).
     */
    function renderSafeMarkdownSections(container, markdownText) {
        container.textContent = '';
        if (!markdownText || !markdownText.trim()) {
            const emptyP = document.createElement('p');
            emptyP.textContent = 'No advisory text returned.';
            container.appendChild(emptyP);
            return;
        }

        const lines = markdownText.replace(/\r\n/g, '\n').split('\n');
        let currentSection = null;
        let currentList = null;

        function ensureSection(defaultTitle) {
            if (!currentSection) {
                currentSection = document.createElement('section');
                currentSection.className = 'md-section';
                if (defaultTitle) {
                    const h4 = document.createElement('h4');
                    h4.textContent = defaultTitle;
                    currentSection.appendChild(h4);
                }
                container.appendChild(currentSection);
            }
            return currentSection;
        }

        function flushList() {
            currentList = null;
        }

        lines.forEach(rawLine => {
            const trimmed = rawLine.trim();
            if (!trimmed) {
                flushList();
                return;
            }

            // Detect section headings such as "## 1. Crop and observations", "**1. Crop and observations**", or "1. Crop and observations"
            const headingMatch =
                trimmed.match(/^#{1,4}\s*(.+)$/) ||
                trimmed.match(/^\*\*(\d+\.\s+[^*]+)\*\*:?\s*$/) ||
                trimmed.match(/^(\d+\.\s+(?:Crop and observations|Possible causes|Immediate checks|Eco-friendly next steps|Prevention|When to consult an agricultural expert|Confidence and limitations))\s*:?$/i);

            if (headingMatch) {
                flushList();
                currentSection = document.createElement('section');
                currentSection.className = 'md-section';
                const h4 = document.createElement('h4');
                h4.textContent = headingMatch[1].replace(/\*\*/g, '').trim();
                currentSection.appendChild(h4);
                container.appendChild(currentSection);
                return;
            }

            const section = ensureSection();

            // Bullet item
            const bulletMatch = trimmed.match(/^[-*•]\s+(.+)$/);
            if (bulletMatch) {
                if (!currentList) {
                    currentList = document.createElement('ul');
                    section.appendChild(currentList);
                }
                const li = document.createElement('li');
                appendInlineBold(li, bulletMatch[1]);
                currentList.appendChild(li);
                return;
            }

            flushList();
            const p = document.createElement('p');
            appendInlineBold(p, trimmed);
            section.appendChild(p);
        });
    }

    function appendInlineBold(parent, text) {
        const parts = text.split(/(\*\*[^*]+\*\*)/g);
        parts.forEach(part => {
            if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
                const strong = document.createElement('strong');
                strong.textContent = part.slice(2, -2);
                parent.appendChild(strong);
            } else if (part) {
                parent.appendChild(document.createTextNode(part));
            }
        });
    }

    // ── Disease Library (/api/encyclopedia + Fallback) ──────
    const VALID_STAGES = new Set(['Seedling', 'Vegetative', 'Flowering', 'Fruiting', 'Harvest', 'Post-harvest']);

    function cleanField(value) {
        if (value === null || value === undefined) return '';
        const str = String(value).trim();
        return /^not stated$/i.test(str) ? '' : str;
    }

    async function ensureLibraryData() {
        if (libraryLoadedFromApi) return;
        try {
            const res = await fetch('/api/encyclopedia?crop=ALL&category=ALL');
            if (res.ok) {
                const payload = await res.json();
                if (Array.isArray(payload) && payload.length > 0) {
                    libraryRecords = payload.map(normalizeApiEncyclopediaRecord);
                    libraryLoadedFromApi = true;
                    renderLibrary();
                }
            }
        } catch (_) {
            // Fall back cleanly to built-in 54-record catalog if backend is unavailable
        }
    }

    function normalizeApiEncyclopediaRecord(item) {
        const rawCat = cleanField(item && (item.category || item.domain)) || 'Disease';
        let normCat = 'Disease';
        if (/pest/i.test(rawCat)) normCat = 'Pest';
        else if (/^nutrition$/i.test(rawCat)) normCat = 'Nutrition';
        else if (/irrig/i.test(rawCat)) normCat = 'Irrigation';
        else if (/cult/i.test(rawCat)) normCat = 'Cultivation';

        let rawCrop = cleanField(item && item.crop) || 'Arecanut';
        if (/pepper/i.test(rawCrop)) rawCrop = 'Pepper';

        const candidateStage = cleanField(item && (item.growthStage || item.stage));
        const safeStage = VALID_STAGES.has(candidateStage) ? candidateStage : 'Vegetative';

        return {
            crop: rawCrop,
            category: normCat,
            subCategory: cleanField(item && item.subCategory) || normCat,
            title: cleanField(item && (item.title || item.topic || item.disorderName)) || 'Advisory Record',
            parts: cleanField(item && (item.affectedParts || item.parts)),
            peakConditions: cleanField(item && item.peakConditions),
            stage: safeStage,
            org: cleanField(item && (item.sourceOrganization || item.org)) || (rawCrop === 'Pepper' ? 'ICAR-IISR' : 'ICAR-CPCRI'),
            summary: cleanField(item && (item.summary || item.symptoms || item.description)) || 'See Crop Doctor for detailed evidence-grounded guidance.'
        };
    }

    function renderAboutCropCard() {
        const profile = CROP_PROFILES[activeLibCrop] || CROP_PROFILES.All;
        aboutCropCard.textContent = '';

        const header = document.createElement('div');
        header.className = 'about-crop-header';

        const h2 = document.createElement('h2');
        h2.textContent = profile.title;

        const bot = document.createElement('span');
        bot.className = 'about-crop-botanical';
        bot.textContent = profile.botanical;

        header.appendChild(h2);
        header.appendChild(bot);

        const summary = document.createElement('p');
        summary.className = 'about-crop-summary';
        summary.textContent = profile.summary;

        const facts = document.createElement('div');
        facts.className = 'about-crop-facts';

        [
            ['Climate & Soil', profile.climate],
            ['Seasonal Watchouts', profile.watchouts],
            ['Knowledge Grounding', profile.sources]
        ].forEach(([label, text]) => {
            const box = document.createElement('div');
            box.className = 'crop-fact';
            const strong = document.createElement('strong');
            strong.textContent = label;
            const span = document.createElement('span');
            span.textContent = text;
            box.appendChild(strong);
            box.appendChild(span);
            facts.appendChild(box);
        });

        aboutCropCard.appendChild(header);
        aboutCropCard.appendChild(summary);
        aboutCropCard.appendChild(facts);
    }

    function renderLibrary() {
        renderAboutCropCard();

        const keyword = librarySearch.value.trim().toLowerCase();
        const filtered = libraryRecords.filter(rec => {
            const catMatch = activeLibCategory === 'All' || rec.category.toLowerCase() === activeLibCategory.toLowerCase();
            const cropMatch = activeLibCrop === 'All' || rec.crop.toLowerCase() === activeLibCrop.toLowerCase();
            if (!catMatch || !cropMatch) return false;

            if (!keyword) return true;
            const haystack = [rec.crop, rec.category, rec.subCategory || '', rec.title, rec.parts || '', rec.peakConditions || '', rec.summary, rec.org].join(' ').toLowerCase();
            return haystack.includes(keyword);
        });

        libraryGrid.textContent = '';

        if (filtered.length === 0) {
            libraryEmpty.hidden = false;
            return;
        }
        libraryEmpty.hidden = true;

        filtered.forEach(rec => {
            const card = document.createElement('article');
            card.className = 'kb-card';

            const top = document.createElement('div');

            const tags = document.createElement('div');
            tags.className = 'kb-card-tags';

            const cropTag = document.createElement('span');
            cropTag.className = 'kb-tag kb-tag-crop';
            cropTag.textContent = rec.crop === 'Pepper' ? 'Black Pepper' : rec.crop;

            const catTag = document.createElement('span');
            catTag.className = 'kb-tag kb-tag-cat';
            catTag.textContent = rec.category;

            const orgTag = document.createElement('span');
            orgTag.className = 'kb-tag kb-tag-org';
            orgTag.textContent = rec.org;

            tags.appendChild(cropTag);
            tags.appendChild(catTag);
            tags.appendChild(orgTag);

            const title = document.createElement('h3');
            title.textContent = rec.title;

            top.appendChild(tags);
            top.appendChild(title);

            if (rec.parts) {
                const parts = document.createElement('div');
                parts.className = 'kb-card-parts';
                parts.textContent = 'Affected: ' + rec.parts;
                top.appendChild(parts);
            } else if (rec.peakConditions) {
                const cond = document.createElement('div');
                cond.className = 'kb-card-parts';
                cond.textContent = 'Focus / Stage: ' + rec.peakConditions;
                top.appendChild(cond);
            }

            const summary = document.createElement('p');
            summary.className = 'kb-card-summary';
            summary.textContent = rec.summary;

            top.appendChild(summary);

            const action = document.createElement('button');
            action.type = 'button';
            action.className = 'btn-pill btn-pill-sage';
            action.textContent = 'Inspect with Crop Doctor →';
            action.addEventListener('click', () => inspectRecordInDoctor(rec));

            card.appendChild(top);
            card.appendChild(action);
            libraryGrid.appendChild(card);
        });
    }

    function inspectRecordInDoctor(rec) {
        selectCrop(rec.crop);
        selectStage(VALID_STAGES.has(rec.stage) ? rec.stage : 'Vegetative');
        symptomsInput.value = rec.parts
            ? `Possible ${rec.title} affecting ${rec.parts}: ${rec.summary}`
            : `Guidance needed on ${rec.title}: ${rec.summary}`;
        symptomsError.classList.remove('visible');
        showPanelState('idleState');
        history.replaceState(null, '', '#diagnose');
        switchView('diagnose', cropDoctorWorkspace);
        setTimeout(() => symptomsInput.focus(), 250);
    }

    libraryCategoryPills.addEventListener('click', event => {
        const btn = event.target.closest('[data-category]');
        if (!btn) return;
        activeLibCategory = btn.dataset.category;
        libraryCategoryPills.querySelectorAll('.pill-choice').forEach(el => {
            const active = el === btn;
            el.classList.toggle('active', active);
            el.setAttribute('aria-selected', String(active));
        });
        renderLibrary();
    });

    libraryCropPills.addEventListener('click', event => {
        const btn = event.target.closest('[data-lib-crop]');
        if (!btn) return;
        activeLibCrop = btn.dataset.libCrop;
        libraryCropPills.querySelectorAll('.pill-choice').forEach(el => {
            const active = el === btn;
            el.classList.toggle('active', active);
            el.setAttribute('aria-selected', String(active));
        });
        renderLibrary();
    });

    librarySearch.addEventListener('input', renderLibrary);

    // ── Initial Route Hydration ─────────────────────────────
    if (window.location.hash === '#encyclopedia') {
        switchView('encyclopedia');
    } else {
        switchView('diagnose');
    }
})();
