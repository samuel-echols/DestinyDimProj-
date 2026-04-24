// Loadout Builder JavaScript

let loadouts = [];
let currentLoadout = null;
let searchResults = [];
let currentPage = 1;
let totalPages = 1;
let totalCombinations = 0;
let pageSize = 50;

// Initialize on page load
document.addEventListener('DOMContentLoaded', () => {
    loadLoadouts();
    loadExotics();

    // Event listeners
    document.getElementById('addLoadoutBtn').addEventListener('click', createNewLoadout);
    document.getElementById('searchBtn').addEventListener('click', searchCombinations);
    document.getElementById('characterClass').addEventListener('change', loadExotics);
});

// Load all loadouts for the user
async function loadLoadouts() {
    try {
        const response = await fetch('/api/loadouts', {
            headers: {
                'Content-Type': 'application/json'
            }
        });

        if (response.ok) {
            loadouts = await response.json();
            renderLoadoutsList();
        }
    } catch (error) {
        console.error('Error loading loadouts:', error);
    }
}

// Render the loadouts list
function renderLoadoutsList() {
    const container = document.getElementById('loadoutsList');

    if (loadouts.length === 0) {
        container.innerHTML = '<div class="empty-state"><p>No loadouts yet</p></div>';
        return;
    }

    container.innerHTML = loadouts.map((loadout, index) => `
        <div class="loadout-item ${currentLoadout?.id === loadout.id ? 'active' : ''}"
             data-loadout-id="${loadout.id}"
             onclick="selectLoadout('${loadout.id}')">
            <div class="loadout-item-header">
                <div class="loadout-item-name">${loadout.name || `Loadout ${index + 1}`}</div>
                <button class="delete-btn" onclick="deleteLoadout(event, '${loadout.id}')">Delete</button>
            </div>
            <div class="loadout-item-class">${loadout.characterClass || 'Unknown'}</div>
            ${loadout.exoticName ? `<div class="loadout-item-stats">Exotic: ${loadout.exoticName}</div>` : ''}
        </div>
    `).join('');

    // Update add button state
    const addBtn = document.getElementById('addLoadoutBtn');
    addBtn.disabled = loadouts.length >= 10;
    if (loadouts.length >= 10) {
        addBtn.textContent = 'Maximum Loadouts Reached (10/10)';
    } else {
        addBtn.textContent = `+ New Loadout (${loadouts.length}/10)`;
    }
}

// Create a new loadout
async function createNewLoadout() {
    const name = prompt('Enter loadout name:');
    if (!name) return;

    const characterClass = document.getElementById('characterClass').value;

    try {
        const response = await fetch('/api/loadouts', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                [csrfHeader]: csrfToken
            },
            body: JSON.stringify({
                name: name,
                characterClass: characterClass,
                targetStats: {},
                totalStats: {}
            })
        });

        if (response.ok) {
            const newLoadout = await response.json();
            loadouts.push(newLoadout);
            renderLoadoutsList();
            alert('Loadout created successfully!');
        } else if (response.status === 400) {
            alert('Maximum number of loadouts (10) reached!');
        }
    } catch (error) {
        console.error('Error creating loadout:', error);
        alert('Error creating loadout');
    }
}

// Select a loadout
function selectLoadout(loadoutId) {
    currentLoadout = loadouts.find(l => l.id === loadoutId);
    renderLoadoutsList();

    // TODO: Display loadout details in the main panel
    console.log('Selected loadout:', currentLoadout);
}

// Delete a loadout
async function deleteLoadout(event, loadoutId) {
    event.stopPropagation();

    if (!confirm('Are you sure you want to delete this loadout?')) {
        return;
    }

    try {
        const response = await fetch(`/api/loadouts/${loadoutId}`, {
            method: 'DELETE',
            headers: {
                [csrfHeader]: csrfToken
            }
        });

        if (response.ok) {
            loadouts = loadouts.filter(l => l.id !== loadoutId);
            if (currentLoadout?.id === loadoutId) {
                currentLoadout = null;
            }
            renderLoadoutsList();
            alert('Loadout deleted successfully!');
        }
    } catch (error) {
        console.error('Error deleting loadout:', error);
        alert('Error deleting loadout');
    }
}

// Load available exotic armor
async function loadExotics() {
    const characterClass = document.getElementById('characterClass').value;
    const exoticSelect = document.getElementById('exoticSelect');

    try {
        const response = await fetch(`/api/loadouts/exotics/${characterClass}`);

        if (response.ok) {
            const exotics = await response.json();

            exoticSelect.innerHTML = '<option value="none">No Exotic (All Legendary)</option>';

            // Group exotics by slot
            const exoticsBySlot = {};
            exotics.forEach(exotic => {
                if (!exoticsBySlot[exotic.slot]) {
                    exoticsBySlot[exotic.slot] = [];
                }
                exoticsBySlot[exotic.slot].push(exotic);
            });

            // Add options grouped by slot
            Object.keys(exoticsBySlot).sort().forEach(slot => {
                const slotGroup = document.createElement('optgroup');
                slotGroup.label = formatSlotName(slot);

                exoticsBySlot[slot].forEach(exotic => {
                    const option = document.createElement('option');
                    option.value = exotic.name;
                    option.textContent = exotic.name;
                    slotGroup.appendChild(option);
                });

                exoticSelect.appendChild(slotGroup);
            });
        }
    } catch (error) {
        console.error('Error loading exotics:', error);
    }
}

// Format slot name for display
function formatSlotName(slot) {
    const slotNames = {
        'HELMET': 'Helmet',
        'GAUNTLETS': 'Gauntlets',
        'CHEST': 'Chest Armor',
        'LEGS': 'Leg Armor',
        'CLASS_ITEM': 'Class Item'
    };
    return slotNames[slot] || slot;
}

// Search for armor combinations
async function searchCombinations(page = 1) {
    currentPage = page;

    const characterClass = document.getElementById('characterClass').value;
    const exoticName = document.getElementById('exoticSelect').value;

    // Collect target stats
    const targetStats = {};
    ['health', 'grenade', 'melee', 'super', 'weapons', 'class'].forEach(stat => {
        const value = parseInt(document.getElementById(stat).value) || 0;
        if (value > 0) {
            targetStats[stat.charAt(0).toUpperCase() + stat.slice(1)] = value;
        }
    });

    if (Object.keys(targetStats).length === 0) {
        alert('Please set at least one target stat greater than 0');
        return;
    }

    // Show loading state
    const resultsSection = document.getElementById('resultsSection');
    const resultsContainer = document.getElementById('resultsContainer');
    const searchBtn = document.getElementById('searchBtn');

    resultsSection.style.display = 'block';
    resultsContainer.innerHTML = `
        <div class="loading">
            <div class="spinner"></div>
            <p>Searching for combinations...</p>
            <p style="font-size: 0.9rem; color: var(--muted); margin-top: 8px;">
                Processing armor combinations in parallel...<br>
                This usually takes 5-15 seconds
            </p>
        </div>
    `;
    searchBtn.disabled = true;
    searchBtn.textContent = 'Searching...';

    // Add a timer to show elapsed time
    const startTime = Date.now();
    const timerInterval = setInterval(() => {
        const elapsed = ((Date.now() - startTime) / 1000).toFixed(1);
        const loadingElement = resultsContainer.querySelector('.loading p:last-child');
        if (loadingElement) {
            loadingElement.innerHTML = `
                Processing armor combinations in parallel...<br>
                Elapsed time: ${elapsed}s
            `;
        }
    }, 100);

    try {
        const response = await fetch('/api/loadouts/find-combinations', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                [csrfHeader]: csrfToken
            },
            body: JSON.stringify({
                characterClass: characterClass,
                exoticName: exoticName === 'none' ? null : exoticName,
                targetStats: targetStats,
                page: currentPage,
                pageSize: pageSize
            })
        });

        if (response.ok) {
            clearInterval(timerInterval);
            const data = await response.json();
            const totalTime = ((Date.now() - startTime) / 1000).toFixed(1);
            console.log('Received data:', data);
            console.log(`Search completed in ${totalTime}s`);
            searchResults = data.combinations || [];
            totalPages = data.totalPages || 0;
            totalCombinations = data.totalCombinations || 0;
            currentPage = data.page || 1;
            console.log('Search results:', searchResults.length, 'combinations');
            renderResults();
        } else {
            clearInterval(timerInterval);
            const errorText = await response.text();
            console.error('Server error:', response.status, errorText);
            resultsContainer.innerHTML = `<div class="empty-state"><h3>Error</h3><p>Failed to search for combinations (${response.status})</p></div>`;
        }
    } catch (error) {
        clearInterval(timerInterval);
        console.error('Error searching combinations:', error);
        resultsContainer.innerHTML = `<div class="empty-state"><h3>Error</h3><p>An error occurred: ${error.message}</p></div>`;
    } finally {
        clearInterval(timerInterval);
        searchBtn.disabled = false;
        searchBtn.textContent = 'Search for Combinations';
    }
}

// Render search results
function renderResults() {
    const resultsContainer = document.getElementById('resultsContainer');
    const resultsCount = document.getElementById('resultsCount');

    if (!searchResults || !Array.isArray(searchResults)) {
        console.error('searchResults is not a valid array:', searchResults);
        resultsContainer.innerHTML = '<div class="empty-state"><h3>Error</h3><p>Invalid data received from server</p></div>';
        return;
    }

    const startIndex = totalCombinations > 0 ? (currentPage - 1) * pageSize + 1 : 0;
    const endIndex = Math.min(currentPage * pageSize, totalCombinations);

    if (totalCombinations === 0) {
        resultsCount.textContent = 'No combinations found';
    } else {
        resultsCount.textContent = `Showing ${startIndex}-${endIndex} of ${totalCombinations} combination${totalCombinations !== 1 ? 's' : ''}`;
    }

    if (searchResults.length === 0) {
        resultsContainer.innerHTML = '<div class="empty-state"><h3>No combinations found</h3><p>Try adjusting your stat requirements or exotic selection</p></div>';
        return;
    }

    const combinationsHtml = searchResults.map((combination, index) =>
        renderCombination(combination, (currentPage - 1) * pageSize + index)
    ).join('');

    const paginationHtml = renderPagination();

    resultsContainer.innerHTML = combinationsHtml + paginationHtml;
}

// Render pagination controls
function renderPagination() {
    if (totalPages <= 1) {
        return '';
    }

    const maxVisiblePages = 5;
    let startPage = Math.max(1, currentPage - Math.floor(maxVisiblePages / 2));
    let endPage = Math.min(totalPages, startPage + maxVisiblePages - 1);

    if (endPage - startPage < maxVisiblePages - 1) {
        startPage = Math.max(1, endPage - maxVisiblePages + 1);
    }

    let html = '<div class="pagination">';

    // Previous button
    html += `<button class="pagination-btn" ${currentPage === 1 ? 'disabled' : ''}
             onclick="searchCombinations(${currentPage - 1})">Previous</button>`;

    // First page
    if (startPage > 1) {
        html += `<button class="pagination-btn" onclick="searchCombinations(1)">1</button>`;
        if (startPage > 2) {
            html += `<span class="pagination-ellipsis">...</span>`;
        }
    }

    // Page numbers
    for (let i = startPage; i <= endPage; i++) {
        html += `<button class="pagination-btn ${i === currentPage ? 'active' : ''}"
                 onclick="searchCombinations(${i})">${i}</button>`;
    }

    // Last page
    if (endPage < totalPages) {
        if (endPage < totalPages - 1) {
            html += `<span class="pagination-ellipsis">...</span>`;
        }
        html += `<button class="pagination-btn" onclick="searchCombinations(${totalPages})">${totalPages}</button>`;
    }

    // Next button
    html += `<button class="pagination-btn" ${currentPage === totalPages ? 'disabled' : ''}
             onclick="searchCombinations(${currentPage + 1})">Next</button>`;

    html += '</div>';
    return html;
}

// Render a single combination
function renderCombination(combination, index) {
    const statNames = ['Health', 'Grenade', 'Melee', 'Super', 'Weapons', 'Class'];

    return `
        <div class="combination-card">
            <div class="combination-header">
                <h3>Combination ${index + 1}</h3>
                <div class="combination-score">Score: ${combination.score.toFixed(1)}</div>
            </div>

            <div class="armor-slots">
                ${renderArmorSlot(combination.helmet, 'Helmet')}
                ${renderArmorSlot(combination.gauntlets, 'Gauntlets')}
                ${renderArmorSlot(combination.chest, 'Chest')}
                ${renderArmorSlot(combination.legs, 'Legs')}
                ${renderArmorSlot(combination.classItem, 'Class Item')}
            </div>

            <div class="stats-summary">
                ${statNames.map(stat => {
                    const value = combination.totalStats[stat] || 0;
                    const met = combination.requirementsMet[stat];
                    return `
                        <div class="stat-box ${met ? 'met' : ''}">
                            <div class="stat-name">${stat}</div>
                            <div class="stat-value">${value}</div>
                        </div>
                    `;
                }).join('')}
            </div>

            <button class="save-loadout-btn" onclick="saveAsLoadout(${index})">Save as Loadout</button>
        </div>
    `;
}

// Render an armor slot
function renderArmorSlot(armor, slotName) {
    if (!armor) {
        return `
            <div class="armor-slot-item">
                <div class="armor-slot-item-name">Empty</div>
                <div class="armor-slot-item-slot">${slotName}</div>
            </div>
        `;
    }

    return `
        <div class="armor-slot-item">
            <img src="${armor.iconUrl || ''}" alt="${armor.name}" />
            <div class="armor-slot-item-name">${armor.name}</div>
            <div class="armor-slot-item-slot">${slotName}</div>
        </div>
    `;
}

// Save a combination as a loadout
async function saveAsLoadout(combinationIndex) {
    if (loadouts.length >= 10) {
        alert('Maximum number of loadouts (10) reached! Please delete a loadout first.');
        return;
    }

    const combination = searchResults[combinationIndex];
    const name = prompt('Enter loadout name:', `Loadout ${loadouts.length + 1}`);

    if (!name) return;

    const characterClass = document.getElementById('characterClass').value;
    const exoticName = document.getElementById('exoticSelect').value;

    // Get target stats
    const targetStats = {};
    ['health', 'grenade', 'melee', 'super', 'weapons', 'class'].forEach(stat => {
        const value = parseInt(document.getElementById(stat).value) || 0;
        if (value > 0) {
            targetStats[stat.charAt(0).toUpperCase() + stat.slice(1)] = value;
        }
    });

    const loadout = {
        name: name,
        characterClass: characterClass,
        helmetInstanceId: combination.helmet?.itemInstanceId,
        gauntletsInstanceId: combination.gauntlets?.itemInstanceId,
        chestInstanceId: combination.chest?.itemInstanceId,
        legsInstanceId: combination.legs?.itemInstanceId,
        classItemInstanceId: combination.classItem?.itemInstanceId,
        helmetHash: combination.helmet?.itemHash,
        gauntletsHash: combination.gauntlets?.itemHash,
        chestHash: combination.chest?.itemHash,
        legsHash: combination.legs?.itemHash,
        classItemHash: combination.classItem?.itemHash,
        exoticName: exoticName === 'none' ? null : exoticName,
        targetStats: targetStats,
        totalStats: combination.totalStats
    };

    try {
        const response = await fetch('/api/loadouts', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                [csrfHeader]: csrfToken
            },
            body: JSON.stringify(loadout)
        });

        if (response.ok) {
            const newLoadout = await response.json();
            loadouts.push(newLoadout);
            renderLoadoutsList();
            alert('Loadout saved successfully!');
        } else if (response.status === 400) {
            alert('Maximum number of loadouts (10) reached!');
        }
    } catch (error) {
        console.error('Error saving loadout:', error);
        alert('Error saving loadout');
    }
}
