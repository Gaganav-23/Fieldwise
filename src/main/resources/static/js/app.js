const imageInput = document.getElementById('imageInput');
const uploadArea = document.getElementById('uploadArea');
const imagePreview = document.getElementById('imagePreview');
const previewImg = document.getElementById('previewImg');

// Handle image file selection
imageInput.addEventListener('change', function () {
    const file = this.files[0];
    if (!file) return;

    if (file.size > 5 * 1024 * 1024) {
        alert('Image must be under 5 MB.');
        this.value = '';
        return;
    }

    const reader = new FileReader();
    reader.onload = event => {
        previewImg.src = event.target.result;
        imagePreview.style.display = 'block';
        uploadArea.style.display = 'none';
    };
    reader.readAsDataURL(file);
});

// Drag-and-drop support
uploadArea.addEventListener('dragover', event => {
    event.preventDefault();
    uploadArea.style.background = '#e8f5e9';
});

uploadArea.addEventListener('dragleave', () => {
    uploadArea.style.background = '';
});

uploadArea.addEventListener('drop', event => {
    event.preventDefault();
    uploadArea.style.background = '';
    const file = event.dataTransfer.files[0];

    if (file && file.type.startsWith('image/')) {
        imageInput.files = event.dataTransfer.files;
        imageInput.dispatchEvent(new Event('change'));
    }
});

function removeImage() {
    imageInput.value = '';
    previewImg.src = '#';
    imagePreview.style.display = 'none';
    uploadArea.style.display = 'block';
}

const form = document.getElementById('farmForm');
const submitBtn = document.getElementById('submitBtn');
const spinner = document.getElementById('spinner');
const btnText = document.getElementById('btnText');
const responseCard = document.getElementById('responseCard');
const responseHeader = document.getElementById('responseHeader');
const responseCropLabel = document.getElementById('responseCropLabel');
const responseBodySection = document.getElementById('responseBodySection');
const responseText = document.getElementById('responseText');
const imageNotice = document.getElementById('imageNotice');
const errorAlert = document.getElementById('errorAlert');

form.addEventListener('submit', async event => {
    event.preventDefault();

    const crop = document.getElementById('crop');
    const stage = document.getElementById('growthStage');
    const symptoms = document.getElementById('symptoms');

    const cropVal = crop.value;
    const stageVal = stage.value;
    const symptomsVal = symptoms.value.trim();

    // Client-side validation display
    document.getElementById('cropError').style.display = cropVal ? 'none' : 'inline';
    document.getElementById('stageError').style.display = stageVal ? 'none' : 'inline';
    document.getElementById('symptomsError').style.display = symptomsVal ? 'none' : 'inline';

    if (!cropVal || !stageVal || !symptomsVal) {
        return;
    }

    // Set loading state
    submitBtn.disabled = true;
    spinner.style.display = 'inline-block';
    btnText.textContent = 'Analysing…';

    // Clear previous feedback
    errorAlert.style.display = 'none';
    errorAlert.textContent = '';
    imageNotice.style.display = 'none';
    responseCard.classList.remove('visible');

    const hasImage = imageInput.files && imageInput.files.length > 0;

    try {
        let res;
        if (hasImage) {
            btnText.textContent = 'Scanning & Analysing…';
            const formData = new FormData();
            formData.append('crop', cropVal);
            formData.append('growthStage', stageVal);
            formData.append('symptoms', symptomsVal);
            formData.append('image', imageInput.files[0]);

            // Submit multipart form without setting Content-Type header so browser sets boundary
            res = await fetch('/api/scan', {
                method: 'POST',
                body: formData
            });
        } else {
            btnText.textContent = 'Analysing…';
            res = await fetch('/api/chat', {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json'
                },
                body: JSON.stringify({
                    crop: cropVal,
                    growthStage: stageVal,
                    symptoms: symptomsVal
                })
            });
        }

        const data = await res.json();

        if (!res.ok) {
            const errorMsg = (data && data.error) ? data.error : ('Request failed with status ' + res.status);
            showError(errorMsg);
            return;
        }

        // Hide preview-only notice since image analysis is now supported
        imageNotice.style.display = 'none';

        // Show successful response
        responseCropLabel.textContent = (data.crop || cropVal) + ' — ' + (data.growthStage || stageVal) + ' Stage';

        // Render model output strictly as text (not HTML)
        responseText.textContent = data.response;

        responseHeader.style.display = 'flex';
        responseBodySection.style.display = 'block';
        responseCard.classList.add('visible');
        responseCard.scrollIntoView({ behavior: 'smooth', block: 'start' });

    } catch (err) {
        showError('Unable to connect to the server. Please ensure the backend is running and Gemini API access is configured.');
    } finally {
        // Always restore the submit button after success or failure
        submitBtn.disabled = false;
        spinner.style.display = 'none';
        btnText.textContent = '🔍 Analyse Crop';
    }
});

function showError(msg) {
    errorAlert.textContent = '⚠️ ' + msg;
    errorAlert.style.display = 'block';
    responseHeader.style.display = 'none';
    responseBodySection.style.display = 'none';
    imageNotice.style.display = 'none';
    responseCard.classList.add('visible');
    responseCard.scrollIntoView({ behavior: 'smooth', block: 'start' });
}
