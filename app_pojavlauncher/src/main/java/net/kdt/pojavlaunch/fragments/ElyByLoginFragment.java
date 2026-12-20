package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;

public class ElyByLoginFragment extends Fragment {

    public static final String TAG = "ELYBY_LOGIN_FRAGMENT";

    public ElyByLoginFragment() {
        super(R.layout.fragment_elyby_login);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        EditText username = view.findViewById(R.id.elyby_username);
        EditText password = view.findViewById(R.id.elyby_password);

        view.findViewById(R.id.elyby_login_button).setOnClickListener(v -> {
            String email = username.getText().toString().trim();
            String pass = password.getText().toString();

            if (email.isEmpty() || pass.isEmpty()) {
                Tools.dialog(
                    requireContext(),
                    "Missing information",
                    "Please enter your Ely.by username and password."
                );
                return;
            }

            ExtraCore.setValue(
                ExtraConstants.ELYBY_LOGIN_TODO,
                new String[]{email, pass}
            );

            password.setText("");
            Tools.swapFragment(
                requireActivity(),
                MainMenuFragment.class,
                MainMenuFragment.TAG,
                null
            );
        });
    }
}
