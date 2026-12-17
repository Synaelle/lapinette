// Runs before the page paints, so it opens in the chosen look without a flash. The pages keep
// this copy in step with the choice stored in storage.local.
document.documentElement.dataset.look = localStorage.getItem('look') ?? 'pocket'
