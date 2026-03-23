package com.durov.thefinder;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.durov.thefinder.ui.CardsFragment;
import com.durov.thefinder.ui.ChatFragment;
import com.durov.thefinder.ui.HistoryFragment;
import com.durov.thefinder.ui.HomeFragment;
import com.durov.thefinder.ui.TransferFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    private final HomeFragment homeFragment         = new HomeFragment();
    private final CardsFragment cardsFragment       = new CardsFragment();
    private final TransferFragment transferFragment = new TransferFragment();
    private final HistoryFragment historyFragment   = new HistoryFragment();
    private final ChatFragment chatFragment         = new ChatFragment();

    private Fragment activeFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);

        if (savedInstanceState == null) showFragment(homeFragment);

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.navHome)     showFragment(homeFragment);
            else if (id == R.id.navCards)    showFragment(cardsFragment);
            else if (id == R.id.navTransfer) showFragment(transferFragment);
            else if (id == R.id.navHistory)  showFragment(historyFragment);
            else if (id == R.id.navChat)     showFragment(chatFragment);
            return true;
        });
    }

    private void showFragment(Fragment fragment) {
        var tx = getSupportFragmentManager().beginTransaction();
        if (activeFragment != null) tx.hide(activeFragment);
        if (!fragment.isAdded()) {
            tx.add(R.id.fragmentContainer, fragment);
        } else {
            tx.show(fragment);
        }
        tx.commit();
        activeFragment = fragment;
    }
}
